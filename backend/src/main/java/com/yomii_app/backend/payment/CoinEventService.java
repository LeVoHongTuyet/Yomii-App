package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinEvent;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

// GA19: sự kiện nhân đôi xu (cuối tuần, lễ Tết...). Nhiều sự kiện trùng giờ thì lấy hệ số lớn nhất, không cộng dồn.
@Service
public class CoinEventService {
    public static final int MAX_MULTIPLIER = 5;
    public static final int MAX_DAYS = 31;

    // Sự kiện đang chạy, gửi cho app để hiện nhãn "x2"
    public record Active(String name, int multiplier, LocalDateTime endAt) {}

    private final EntityManager entities;

    public CoinEventService(EntityManager entities) {
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    public Active active(LocalDateTime now) {
        return entities.createQuery("""
                        select e from CoinEvent e where e.startAt <= :now and e.endAt > :now""", CoinEvent.class)
                .setParameter("now", now).getResultStream()
                .max(Comparator.comparing(CoinEvent::getMultiplier).thenComparing(CoinEvent::getEndAt))
                .map(e -> new Active(e.getName(), e.getMultiplier(), e.getEndAt())).orElse(null);
    }

    public int multiplier(LocalDateTime now) {
        Active event = active(now);
        return event == null ? 1 : event.multiplier();
    }

    @Transactional(readOnly = true)
    public List<CoinEvent> list() {
        return entities.createQuery("select e from CoinEvent e order by e.startAt desc, e.id desc", CoinEvent.class)
                .setMaxResults(200).getResultList();
    }

    @Transactional
    public CoinEvent create(String name, Integer multiplier, LocalDateTime startAt, LocalDateTime endAt, String actor) {
        String title = name == null ? "" : name.strip();
        if (title.isEmpty()) throw new IllegalArgumentException("Nhập tên sự kiện.");
        if (title.length() > 80) throw new IllegalArgumentException("Tên sự kiện tối đa 80 ký tự.");
        int factor = multiplier == null ? 2 : multiplier;
        if (factor < 2 || factor > MAX_MULTIPLIER) {
            throw new IllegalArgumentException("Hệ số thưởng từ 2 đến " + MAX_MULTIPLIER + " lần.");
        }
        if (startAt == null || endAt == null) throw new IllegalArgumentException("Chọn giờ bắt đầu và giờ kết thúc.");
        LocalDateTime start = startAt.withSecond(0).withNano(0);
        LocalDateTime end = endAt.withSecond(0).withNano(0);
        if (!end.isAfter(start)) throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu.");
        if (!end.isAfter(LocalDateTime.now())) throw new IllegalArgumentException("Giờ kết thúc đã qua.");
        if (start.plusDays(MAX_DAYS).isBefore(end)) {
            throw new IllegalArgumentException("Một sự kiện kéo dài tối đa " + MAX_DAYS + " ngày.");
        }
        CoinEvent event = new CoinEvent();
        event.setName(title);
        event.setMultiplier(factor);
        event.setStartAt(start);
        event.setEndAt(end);
        event.setCreatedBy(actor);
        entities.persist(event);
        return event;
    }

    // Sự kiện chưa bắt đầu thì xóa hẳn; đang chạy thì kết thúc ngay để lịch sử vẫn còn; đã xong thì không đổi
    @Transactional
    public String stop(Long id) {
        CoinEvent event = entities.find(CoinEvent.class, id);
        if (event == null) throw new IllegalArgumentException("Không tìm thấy sự kiện.");
        LocalDateTime now = LocalDateTime.now().withNano(0);
        if (event.upcomingAt(now)) {
            entities.remove(event);
            return "Đã hủy sự kiện " + event.getName() + ".";
        }
        if (event.activeAt(now)) {
            event.setEndAt(now);
            return "Đã kết thúc sớm sự kiện " + event.getName() + ".";
        }
        throw new IllegalArgumentException("Sự kiện này đã kết thúc.");
    }
}
