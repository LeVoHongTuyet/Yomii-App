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
    public record Status(boolean checkedToday, int streak, int reward, List<Day> week) {}
    public record Result(boolean claimed, int coins, long balance, Status status) {}

    private final EntityManager entities;
    private final CoinSettings settings;

    public CheckInService(EntityManager entities, CoinSettings settings) {
        this.entities = entities;
        this.settings = settings;
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    static int reward(int[] rewards, int streak) {
        return rewards[(streak - 1) % rewards.length];
    }

    @Transactional(readOnly = true)
    public Status status(String userId, LocalDate today) {
        return status(last(userId), today, settings.checkinRewards());
    }

    @Transactional
    public Result checkIn(String userId, LocalDate today) {
        // Khóa ví để hai lần bấm cùng lúc không cộng hai lần
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        CheckIn last = last(userId);
        if (last != null && last.getDay().equals(today)) {
            return new Result(false, 0, user.getCoins(), status(last, today, settings.checkinRewards()));
        }
        int streak = last != null && last.getDay().equals(today.minusDays(1)) ? last.getStreak() + 1 : 1;
        int[] rewards = settings.checkinRewards();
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
        txn.setNote("Chuỗi " + streak + " ngày liên tiếp");
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        return new Result(true, coins, user.getCoins(), status(checkIn, today, rewards));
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
