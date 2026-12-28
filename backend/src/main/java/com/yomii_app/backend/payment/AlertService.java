package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.TopupComplaint;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// GA21: cảnh báo bất thường trên Dashboard. Ngưỡng chỉnh ở trang Cài đặt xu.
@Service
public class AlertService {
    // level: danger (cần xem ngay) hoặc warning; link: trang admin để xử lý
    public record Alert(String level, String icon, String title, String detail, String link) {}

    static final List<String> FREE_TYPES = List.of(CoinTransaction.CHECKIN, CoinTransaction.MISSION,
            CoinTransaction.GIFT, CoinTransaction.ADJUST);
    static final int LIMIT = 5;

    private final EntityManager entities;
    private final CoinSettings settings;

    public AlertService(EntityManager entities, CoinSettings settings) {
        this.entities = entities;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public List<Alert> alerts(LocalDateTime now) {
        List<Alert> alerts = new ArrayList<>();
        LocalDateTime dayStart = now.toLocalDate().atStartOfDay();

        // Một tài khoản nạp quá nhiều tiền trong ngày
        entities.createQuery("""
                        select t.username, sum(t.amount), count(t) from CoinTransaction t
                        where t.type in ('TOPUP', 'VIP') and t.status = 'SUCCESS' and t.completedAt >= :start
                        group by t.username having sum(t.amount) >= :limit order by sum(t.amount) desc""", Object[].class)
                .setParameter("start", dayStart).setParameter("limit", (long) settings.alertTopup())
                .setMaxResults(LIMIT).getResultList()
                .forEach(r -> alerts.add(new Alert("danger", "bi-cash-coin",
                        r[0] + " nạp " + vnd(((Number) r[1]).longValue()) + " hôm nay",
                        r[2] + " giao dịch, vượt mức " + vnd(settings.alertTopup()) + " một ngày.",
                        "/admin/transactions?user=" + encode(r[0]) + "&from=" + now.toLocalDate() + "&to=" + now.toLocalDate())));

        // Một tài khoản nhận quá nhiều xu miễn phí (điểm danh, nhiệm vụ, mã quà, admin cộng) trong ngày
        entities.createQuery("""
                        select t.username, sum(t.coins), count(t) from CoinTransaction t
                        where t.type in :types and t.status = 'SUCCESS' and t.coins > 0 and t.createAt >= :start
                        group by t.username having sum(t.coins) >= :limit order by sum(t.coins) desc""", Object[].class)
                .setParameter("types", FREE_TYPES).setParameter("start", dayStart)
                .setParameter("limit", (long) settings.alertFreeCoins()).setMaxResults(LIMIT).getResultList()
                .forEach(r -> alerts.add(new Alert("warning", "bi-coin",
                        r[0] + " nhận " + number(((Number) r[1]).longValue()) + " xu miễn phí hôm nay",
                        r[2] + " lần cộng xu (điểm danh, nhiệm vụ, mã quà, điều chỉnh), vượt mức "
                                + number(settings.alertFreeCoins()) + " xu.",
                        "/admin/transactions?user=" + encode(r[0]) + "&from=" + now.toLocalDate() + "&to=" + now.toLocalDate())));

        // Một mã quà bị dùng quá nhanh trong 1 giờ qua
        entities.createQuery("""
                        select g.id, g.code, count(r) from GiftRedemption r join r.giftCode g
                        where r.createAt >= :since group by g.id, g.code having count(r) >= :limit order by count(r) desc""", Object[].class)
                .setParameter("since", now.minusHours(1)).setParameter("limit", (long) settings.alertGiftHour())
                .setMaxResults(LIMIT).getResultList()
                .forEach(r -> alerts.add(new Alert("warning", "bi-gift",
                        "Mã " + r[1] + " được dùng " + r[2] + " lần trong 1 giờ",
                        "Vượt mức " + settings.alertGiftHour() + " lượt mỗi giờ. Kiểm tra mã có bị lộ không.",
                        "/admin/gift-codes?view=" + r[0])));

        // Khiếu nại nạp xu đang tồn
        Object[] open = entities.createQuery("""
                        select count(c), min(c.createAt) from TopupComplaint c where c.status = :open""", Object[].class)
                .setParameter("open", TopupComplaint.OPEN).getSingleResult();
        long openCount = ((Number) open[0]).longValue();
        if (openCount >= settings.alertComplaints()) {
            LocalDateTime oldest = (LocalDateTime) open[1];
            long hours = oldest == null ? 0 : Math.max(0, Duration.between(oldest, now).toHours());
            alerts.add(new Alert("danger", "bi-chat-square-text", openCount + " khiếu nại nạp xu đang chờ xử lý",
                    "Cũ nhất đã chờ " + (hours >= 24 ? hours / 24 + " ngày" : hours + " giờ") + ".", "/admin/complaints"));
        }
        return alerts;
    }

    private static String encode(Object value) {
        return java.net.URLEncoder.encode(String.valueOf(value), java.nio.charset.StandardCharsets.UTF_8);
    }

    static String vnd(long amount) {
        return number(amount) + "đ";
    }

    static String number(long value) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(value);
    }
}
