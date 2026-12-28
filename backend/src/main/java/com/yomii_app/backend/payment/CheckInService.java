package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CheckIn;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

// Điểm danh nhận xu (GM10). Chuỗi 7 ngày, ngày thứ 7 thưởng lớn rồi quay lại ngày 1; lỡ một ngày thì tính lại từ đầu.
@Service
public class CheckInService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    // Mặc định; admin đổi ở trang Cài đặt xu (GA13)
    public static final int[] REWARDS = {10, 10, 10, 20, 20, 20, 50};

    public record Day(int day, int coins, boolean done, boolean today) {}
    // streak: chuỗi hiện tại (0 nếu đã đứt); reward: xu của lần điểm danh hôm nay (đã nhận hoặc sắp nhận)
    // event: sự kiện nhân xu đang chạy (GA19), null nếu không có; coins trong week đã nhân hệ số
    public record Status(boolean checkedToday, int streak, int reward, List<Day> week, CoinEventService.Active event) {
        public Status(boolean checkedToday, int streak, int reward, List<Day> week) {
            this(checkedToday, streak, reward, week, null);
        }
    }
    public record Result(boolean claimed, int coins, long balance, Status status) {}

    private final EntityManager entities;
    private final CoinSettings settings;
    private final CoinEventService events;

    public CheckInService(EntityManager entities, CoinSettings settings, CoinEventService events) {
        this.entities = entities;
        this.settings = settings;
        this.events = events;
    }

    // Mức thưởng 7 ngày, đã nhân hệ số sự kiện nếu đang có
    private int[] rewards(CoinEventService.Active event) {
        int[] base = settings.checkinRewards();
        if (event == null) return base;
        int[] boosted = new int[base.length];
        for (int i = 0; i < base.length; i++) boosted[i] = base[i] * event.multiplier();
        return boosted;
    }

    private static Status withEvent(Status status, CoinEventService.Active event) {
        return new Status(status.checkedToday(), status.streak(), status.reward(), status.week(), event);
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    static int reward(int[] rewards, int streak) {
        return rewards[(streak - 1) % rewards.length];
    }

    @Transactional(readOnly = true)
    public Status status(String userId, LocalDate today) {
        CoinEventService.Active event = events.active(LocalDateTime.now());
        return received(userId, withEvent(status(last(userId), today, rewards(event)), event), today);
    }

    // Ngày đã điểm danh hiện đúng số xu đã nhận lúc đó (có thể khác mức hiện tại nếu lúc ấy có/không có
    // sự kiện nhân xu, hoặc admin đã đổi mức thưởng); ngày chưa tới mới hiện mức hiện tại.
    private Status received(String userId, Status status, LocalDate today) {
        int lastDone = 0;
        for (Day d : status.week()) if (d.done()) lastDone = d.day();
        if (lastDone == 0) return status;
        LocalDate lastDay = status.checkedToday() ? today : today.minusDays(1);
        LocalDate first = lastDay.minusDays(lastDone - 1L);
        java.util.Map<LocalDate, Integer> got = new java.util.HashMap<>();
        entities.createQuery("select c from CheckIn c where c.user.id = :user and c.day >= :from and c.day <= :to", CheckIn.class)
                .setParameter("user", userId).setParameter("from", first).setParameter("to", lastDay)
                .getResultList().forEach(c -> got.put(c.getDay(), c.getCoins()));
        List<Day> week = status.week().stream().map(d -> {
            Integer coins = d.done() ? got.get(first.plusDays(d.day() - 1L)) : null;
            return coins == null ? d : new Day(d.day(), coins, true, d.today());
        }).toList();
        int reward = status.checkedToday() && got.containsKey(today) ? got.get(today) : status.reward();
        return new Status(status.checkedToday(), status.streak(), reward, week, status.event());
    }

    @Transactional
    public Result checkIn(String userId, LocalDate today) {
        // Khóa ví để hai lần bấm cùng lúc không cộng hai lần
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        CheckIn last = last(userId);
        CoinEventService.Active event = events.active(LocalDateTime.now());
        int[] rewards = rewards(event);
        if (last != null && last.getDay().equals(today)) {
            return new Result(false, 0, user.getCoins(), received(userId, withEvent(status(last, today, rewards), event), today));
        }
        int streak = last != null && last.getDay().equals(today.minusDays(1)) ? last.getStreak() + 1 : 1;
        int coins = reward(rewards, streak);

        CheckIn checkIn = new CheckIn();
        checkIn.setUser(user);
        checkIn.setDay(today);
        checkIn.setStreak(streak);
        checkIn.setCoins(coins);
        entities.persist(checkIn);

        user.setCoins(user.getCoins() + coins);
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.CHECKIN);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) coins);
        txn.setBalanceAfter(user.getCoins());
        txn.setNote("Chuỗi " + streak + " ngày liên tiếp"
                + (event == null ? "" : " · " + event.name() + " x" + event.multiplier()));
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        return new Result(true, coins, user.getCoins(), received(userId, withEvent(status(checkIn, today, rewards), event), today));
    }

    private CheckIn last(String userId) {
        return entities.createQuery("select c from CheckIn c where c.user.id = :user order by c.day desc", CheckIn.class)
                .setParameter("user", userId).setMaxResults(1).getResultStream().findFirst().orElse(null);
    }

    static Status status(CheckIn last, LocalDate today, int[] REWARDS) {
        boolean checked = last != null && last.getDay().equals(today);
        boolean alive = last != null && (checked || last.getDay().equals(today.minusDays(1)));
        int streak = alive ? last.getStreak() : 0;
        int slotStreak = checked ? streak : streak + 1;   // lượt của hôm nay trong chuỗi
        int slot = (slotStreak - 1) % REWARDS.length + 1;  // 1..7
        List<Day> week = new ArrayList<>();
        for (int i = 1; i <= REWARDS.length; i++) {
            week.add(new Day(i, REWARDS[i - 1], i < slot || (checked && i == slot), i == slot));
        }
        return new Status(checked, streak, REWARDS[slot - 1], week);
    }
}
