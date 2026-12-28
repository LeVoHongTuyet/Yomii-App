package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.DailyRead;
import com.yomii_app.backend.entity.MissionClaim;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// GM12: nhiệm vụ hằng ngày. Tiến độ tính từ việc đã làm trong ngày (giờ Việt Nam); xong thì bấm nhận xu, mỗi nhiệm vụ một lần.
@Service
public class MissionService {
    public static final String READ = "READ";
    public static final String COMMENT = "COMMENT";
    public static final String RATE = "RATE";

    // coins đã nhân hệ số sự kiện (GA19); baseCoins là mức thường, bằng coins khi không có sự kiện
    public record Mission(String key, String title, int progress, int target, int coins, boolean done, boolean claimed,
                          int baseCoins) {}
    public record ClaimResult(boolean claimed, int coins, long balance, List<Mission> missions) {}

    private final EntityManager entities;
    private final CoinSettings settings;
    private final CoinEventService events;

    public MissionService(EntityManager entities, CoinSettings settings, CoinEventService events) {
        this.entities = entities;
        this.settings = settings;
        this.events = events;
    }

    // Gọi khi người đọc mở một chương; mở lại cùng chương trong ngày thì bỏ qua
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String userId, Long chapterId, Long storyId, LocalDate day) {
        if (userId == null || chapterId == null) return;
        long exists = entities.createQuery("""
                        select count(d) from DailyRead d where d.userId = :user and d.day = :day and d.chapterId = :chapter""", Long.class)
                .setParameter("user", userId).setParameter("day", day).setParameter("chapter", chapterId).getSingleResult();
        if (exists == 0) entities.persist(new DailyRead(userId, day, chapterId, storyId));
    }

    @Transactional(readOnly = true)
    public List<Mission> missions(String userId, LocalDate day) {
        // Ngày tính theo giờ Việt Nam; giờ lưu trong bảng là giờ máy chủ
        LocalDateTime start = serverTime(day);
        LocalDateTime end = serverTime(day.plusDays(1));
        long read = entities.createQuery("select count(d) from DailyRead d where d.userId = :user and d.day = :day", Long.class)
                .setParameter("user", userId).setParameter("day", day).getSingleResult();
        long comments = entities.createQuery("""
                        select count(c) from Comment c where c.user.id = :user and c.createAt >= :start and c.createAt < :end""", Long.class)
                .setParameter("user", userId).setParameter("start", start).setParameter("end", end).getSingleResult();
        long ratings = entities.createQuery("""
                        select count(r) from Rating r where r.user.id = :user
                        and ((r.createAt >= :start and r.createAt < :end) or (r.updateAt >= :start and r.updateAt < :end))""", Long.class)
                .setParameter("user", userId).setParameter("start", start).setParameter("end", end).getSingleResult();
        Set<String> claimed = entities.createQuery("""
                        select m.key from MissionClaim m where m.userId = :user and m.day = :day""", String.class)
                .setParameter("user", userId).setParameter("day", day).getResultStream().collect(Collectors.toSet());
        int target = settings.missionReadTarget();
        int factor = events.multiplier(LocalDateTime.now());
        return List.of(
                mission(READ, "Đọc " + target + " chương", read, target, settings.missionReadCoins(), factor, claimed),
                mission(COMMENT, "Viết 1 bình luận", comments, 1, settings.missionCommentCoins(), factor, claimed),
                mission(RATE, "Đánh giá 1 truyện", ratings, 1, settings.missionRateCoins(), factor, claimed));
    }

    static LocalDateTime serverTime(LocalDate vietnamDay) {
        return vietnamDay.atStartOfDay(CheckInService.ZONE).withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    private static Mission mission(String key, String title, long count, int target, int coins, int factor, Set<String> claimed) {
        int progress = (int) Math.min(count, target);
        return new Mission(key, title, progress, target, coins * factor, progress >= target, claimed.contains(key), coins);
    }

    @Transactional
    public ClaimResult claim(String userId, String key, LocalDate day) {
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        String wanted = key == null ? "" : key.strip().toUpperCase();
        Mission mission = missions(userId, day).stream().filter(m -> m.key().equals(wanted)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có nhiệm vụ này."));
        if (mission.claimed()) return new ClaimResult(false, 0, user.getCoins(), missions(userId, day));
        if (!mission.done()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bạn chưa hoàn thành nhiệm vụ \"" + mission.title() + "\".");
        }
        entities.persist(new MissionClaim(userId, day, mission.key(), mission.coins()));
        user.setCoins(user.getCoins() + mission.coins());
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.MISSION);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) mission.coins());
        txn.setBalanceAfter(user.getCoins());
        txn.setNote(mission.title() + (mission.coins() > mission.baseCoins()
                ? " · thưởng x" + (mission.coins() / Math.max(1, mission.baseCoins())) : ""));
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        entities.flush();
        return new ClaimResult(true, mission.coins(), user.getCoins(), missions(userId, day));
    }
}
