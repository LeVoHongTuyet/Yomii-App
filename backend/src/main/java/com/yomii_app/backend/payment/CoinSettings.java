package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.AppSetting;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

// GA13: thưởng và giá xu chỉnh được trên admin. Chưa lưu thì dùng giá trị mặc định.
@Service
public class CoinSettings {
    public static final String UNLOCK_PRICE = "unlock.price";
    public static final String CHECKIN_REWARDS = "checkin.rewards";
    public static final String BUNDLE_DISCOUNT = "bundle.discount";
    public static final String MISSION_READ_TARGET = "mission.read.target";
    public static final String MISSION_READ = "mission.read.coins";
    public static final String MISSION_COMMENT = "mission.comment.coins";
    public static final String MISSION_RATE = "mission.rate.coins";

    static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put(UNLOCK_PRICE, "50");
        DEFAULTS.put(CHECKIN_REWARDS, "10,10,10,20,20,20,50");
        DEFAULTS.put(BUNDLE_DISCOUNT, "10");
        DEFAULTS.put(MISSION_READ_TARGET, "3");
        DEFAULTS.put(MISSION_READ, "10");
        DEFAULTS.put(MISSION_COMMENT, "10");
        DEFAULTS.put(MISSION_RATE, "10");
    }

    private final EntityManager entities;
    private volatile Map<String, String> cache;

    public CoinSettings(EntityManager entities) {
        this.entities = entities;
    }

    private Map<String, String> values() {
        Map<String, String> current = cache;
        if (current == null) {
            Map<String, String> loaded = new HashMap<>(DEFAULTS);
            entities.createQuery("select s from AppSetting s", AppSetting.class).getResultList()
                    .forEach(s -> loaded.put(s.getKey(), s.getValue()));
            cache = current = Map.copyOf(loaded);
        }
        return current;
    }

    private int number(String key) {
        try {
            return Integer.parseInt(values().get(key).strip());
        } catch (RuntimeException e) {
            return Integer.parseInt(DEFAULTS.get(key));
        }
    }

    public int unlockPrice() { return number(UNLOCK_PRICE); }
    public int bundleDiscount() { return number(BUNDLE_DISCOUNT); }
    public int missionReadTarget() { return number(MISSION_READ_TARGET); }
    public int missionReadCoins() { return number(MISSION_READ); }
    public int missionCommentCoins() { return number(MISSION_COMMENT); }
    public int missionRateCoins() { return number(MISSION_RATE); }

    public int[] checkinRewards() {
        try {
            return parseRewards(values().get(CHECKIN_REWARDS));
        } catch (IllegalArgumentException e) {
            return parseRewards(DEFAULTS.get(CHECKIN_REWARDS));
        }
    }

    // Giá trị hiện tại cho form admin
    public Map<String, String> snapshot() {
        Map<String, String> result = new LinkedHashMap<>();
        DEFAULTS.keySet().forEach(k -> result.put(k, values().get(k)));
        return result;
    }

    public record Form(Integer unlockPrice, String checkinRewards, Integer bundleDiscount, Integer missionReadTarget,
                       Integer missionRead, Integer missionComment, Integer missionRate) {}

    @Transactional
    public void save(Form form) {
        Map<String, String> next = new LinkedHashMap<>();
        next.put(UNLOCK_PRICE, String.valueOf(range(form.unlockPrice(), 1, 10_000, "Giá mở khóa một chương")));
        next.put(CHECKIN_REWARDS, Arrays.stream(parseRewards(form.checkinRewards())).mapToObj(String::valueOf)
                .collect(Collectors.joining(",")));
        next.put(BUNDLE_DISCOUNT, String.valueOf(range(form.bundleDiscount(), 0, 90, "Giảm giá mở trọn bộ (%)")));
        next.put(MISSION_READ_TARGET, String.valueOf(range(form.missionReadTarget(), 1, 50, "Số chương cần đọc")));
        next.put(MISSION_READ, String.valueOf(range(form.missionRead(), 0, 10_000, "Thưởng nhiệm vụ đọc")));
        next.put(MISSION_COMMENT, String.valueOf(range(form.missionComment(), 0, 10_000, "Thưởng nhiệm vụ bình luận")));
        next.put(MISSION_RATE, String.valueOf(range(form.missionRate(), 0, 10_000, "Thưởng nhiệm vụ đánh giá")));
        next.forEach((key, value) -> {
            AppSetting setting = entities.find(AppSetting.class, key);
            if (setting == null) entities.persist(new AppSetting(key, value));
            else setting.setValue(value);
        });
        entities.flush();
        cache = null;
    }

    private static int range(Integer value, int min, int max, String label) {
        if (value == null || value < min || value > max) {
            throw new IllegalArgumentException(label + " phải từ " + min + " đến " + max + ".");
        }
        return value;
    }

    static int[] parseRewards(String text) {
        if (text == null) throw new IllegalArgumentException("Nhập đủ 7 mức thưởng điểm danh.");
        String[] parts = text.split("[,;\\s]+");
        int[] rewards = Arrays.stream(parts).filter(p -> !p.isBlank()).mapToInt(p -> {
            try {
                return Integer.parseInt(p.strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Thưởng điểm danh chỉ gồm số, cách nhau bằng dấu phẩy.");
            }
        }).toArray();
        if (rewards.length != 7) throw new IllegalArgumentException("Thưởng điểm danh cần đúng 7 mức, mỗi ngày một mức.");
        for (int r : rewards) {
            if (r < 0 || r > 10_000) throw new IllegalArgumentException("Mỗi mức thưởng điểm danh từ 0 đến 10000 xu.");
        }
        return rewards;
    }

    // Test đổi cài đặt xong thì xóa bộ nhớ đệm
    public void clearCache() {
        cache = null;
    }
}
