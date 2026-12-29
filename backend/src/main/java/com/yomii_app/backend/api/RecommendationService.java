package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Gợi ý truyện theo thói quen đọc: thể loại và loại truyện hay đọc, truyện mà người đọc giống bạn cũng đọc.
// Bỏ truyện đã đọc, đã thích, đã chấm điểm thấp. Chưa có lịch sử thì gợi ý truyện thịnh hành.
@Service
public class RecommendationService {
    static final int HISTORY_DAYS = 120;
    static final int MAX_SIZE = 30;

    public record Recommendation(StoryItem story, String reason) {}

    private final EntityManager entities;
    private final ReadingApiService reading;

    public RecommendationService(EntityManager entities, ReadingApiService reading) {
        this.entities = entities;
        this.reading = reading;
    }

    @Transactional(readOnly = true)
    public List<Recommendation> forUser(String userId, int size) {
        int limit = Math.max(1, Math.min(size, MAX_SIZE));
        Map<Long, Double> liked = userId == null ? Map.of() : signals(userId);
        Set<Long> seen = new HashSet<>(liked.keySet());
        if (userId != null) seen.addAll(disliked(userId));
        if (liked.values().stream().noneMatch(w -> w > 0)) return popular(seen, limit, "Đang thịnh hành");

        // Mức yêu thích từng thể loại và loại truyện, theo các truyện đã đọc/thích
        Map<Long, Double> categoryWeight = new HashMap<>();
        Map<Long, String> categoryName = new HashMap<>();
        Map<String, Double> typeWeight = new HashMap<>();
        Map<Long, String> titles = new HashMap<>();
        for (Story s : stories(liked.keySet())) {
            double w = liked.getOrDefault(s.getId(), 0.0);
            if (w <= 0) continue;
            titles.put(s.getId(), s.getTitle());
            typeWeight.merge(s.getType() == null ? "" : s.getType(), w, Double::sum);
            for (Category c : s.getCategories()) {
                if (c.getDeletedAt() != null || !Boolean.TRUE.equals(c.getStatus())) continue;
                categoryWeight.merge(c.getId(), w, Double::sum);
                categoryName.put(c.getId(), c.getName());
            }
        }
        double topCategory = categoryWeight.values().stream().mapToDouble(Double::doubleValue).max().orElse(1);
        double totalType = typeWeight.values().stream().mapToDouble(Double::doubleValue).sum();

        // Người đọc cùng truyện với bạn còn đọc gì (đếm số người)
        Map<Long, Long> coRead = new HashMap<>();
        // Truyện của bạn có nhiều người đọc chung nhất với từng ứng viên: {id truyện của bạn, số người}
        Map<Long, long[]> coReadVia = new HashMap<>();
        List<Long> loved = liked.entrySet().stream().filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed()).limit(20).map(Map.Entry::getKey).toList();
        if (!loved.isEmpty()) {
            LocalDate since = LocalDate.now().minusDays(HISTORY_DAYS);
            for (Object[] r : entities.createQuery("""
                            select b.storyId, a.storyId, count(distinct b.userId) from DailyRead a, DailyRead b
                            where a.userId = b.userId and a.userId <> :me and a.storyId in :mine and b.storyId not in :mine
                              and a.day >= :since and b.day >= :since
                            group by b.storyId, a.storyId""", Object[].class)
                    .setParameter("me", userId).setParameter("mine", loved).setParameter("since", since)
                    .setMaxResults(500).getResultList()) {
                Long story = (Long) r[0];
                long people = (Long) r[2];
                coRead.merge(story, people, Long::sum);
                long[] best = coReadVia.get(story);
                if (best == null || people > best[1]) coReadVia.put(story, new long[]{(Long) r[1], people});
            }
        }
        long topCoRead = coRead.values().stream().mapToLong(Long::longValue).max().orElse(1);

        // Ứng viên: truyện cùng thể loại yêu thích và truyện người khác cũng đọc
        Set<Long> candidateIds = new HashSet<>(coRead.keySet());
        List<Long> favoriteCategories = categoryWeight.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed()).limit(5).map(Map.Entry::getKey).toList();
        if (!favoriteCategories.isEmpty()) {
            candidateIds.addAll(entities.createQuery("""
                            select distinct s.id from Story s join s.categories c
                            where c.id in :cats and s.deletedAt is null and s.isPublished = true""", Long.class)
                    .setParameter("cats", favoriteCategories).setMaxResults(400).getResultList());
        }
        candidateIds.removeAll(seen);
        long maxViews = 1;
        List<Story> candidates = stories(candidateIds).stream()
                .filter(s -> s.getDeletedAt() == null && Boolean.TRUE.equals(s.getPublished())).toList();
        for (Story s : candidates) maxViews = Math.max(maxViews, s.getViewCount() == null ? 0 : s.getViewCount());

        record Scored(Story story, double score, String reason) {}
        List<Scored> scored = new ArrayList<>();
        LocalDateTime recent = LocalDateTime.now().minusDays(14);
        for (Story s : candidates) {
            double cat = 0;
            Long bestCategory = null;
            for (Category c : s.getCategories()) {
                double w = categoryWeight.getOrDefault(c.getId(), 0.0) / topCategory;
                if (w > cat) {
                    cat = w;
                    bestCategory = c.getId();
                }
            }
            double type = totalType <= 0 ? 0 : typeWeight.getOrDefault(s.getType() == null ? "" : s.getType(), 0.0) / totalType;
            double co = coRead.getOrDefault(s.getId(), 0L) / (double) topCoRead;
            double views = Math.log1p(s.getViewCount() == null ? 0 : s.getViewCount()) / Math.log1p(maxViews);
            double fresh = s.getUpdateAt() != null && s.getUpdateAt().isAfter(recent) ? 0.15 : 0;
            double score = 3 * cat + 1 * type + 2.5 * co + 0.6 * views + fresh;
            String reason;
            long[] via = coReadVia.get(s.getId());
            if (co >= 0.5 && via != null && titles.containsKey(via[0])) {
                reason = "Người đọc \"" + titles.get(via[0]) + "\" cũng đọc";
            } else if (bestCategory != null && cat >= 0.3) {
                reason = "Vì bạn hay đọc " + categoryName.get(bestCategory);
            } else {
                reason = "Có thể hợp gu bạn";
            }
            scored.add(new Scored(s, score, reason));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        List<Recommendation> result = new ArrayList<>(scored.stream().limit(limit)
                .map(x -> new Recommendation(reading.storyItem(x.story()), x.reason())).toList());
        // Chưa đủ thì bù truyện thịnh hành
        if (result.size() < limit) {
            Set<Long> skip = new HashSet<>(seen);
            result.forEach(r -> skip.add(r.story().id()));
            result.addAll(popular(skip, limit - result.size(), "Đang thịnh hành"));
        }
        return result;
    }

    // Điểm quan tâm theo truyện: số chương đã đọc, lịch sử, yêu thích, đánh giá cao
    private Map<Long, Double> signals(String userId) {
        Map<Long, Double> weight = new HashMap<>();
        LocalDate since = LocalDate.now().minusDays(HISTORY_DAYS);
        for (Object[] r : entities.createQuery("""
                        select d.storyId, count(distinct d.chapterId) from DailyRead d
                        where d.userId = :u and d.day >= :since and d.storyId is not null group by d.storyId""", Object[].class)
                .setParameter("u", userId).setParameter("since", since).getResultList()) {
            weight.merge((Long) r[0], 1 + Math.min(4, Math.log1p((Long) r[1])), Double::sum);
        }
        for (Long id : entities.createQuery("""
                        select h.story.id from ReadingHistory h where h.user.id = :u and h.deletedAt is null""", Long.class)
                .setParameter("u", userId).setMaxResults(200).getResultList()) {
            weight.merge(id, 1.0, Double::sum);
        }
        for (Long id : entities.createQuery("""
                        select f.story.id from Favorite f where f.user.id = :u and f.deletedAt is null""", Long.class)
                .setParameter("u", userId).setMaxResults(200).getResultList()) {
            weight.merge(id, 3.0, Double::sum);
        }
        for (Object[] r : entities.createQuery("select r.story.id, r.score from Rating r where r.user.id = :u", Object[].class)
                .setParameter("u", userId).getResultList()) {
            int score = (Integer) r[1];
            if (score >= 4) weight.merge((Long) r[0], 2.0, Double::sum);
        }
        return weight;
    }

    // Truyện chấm 1–2 sao: không gợi ý lại, cũng không tính vào gu đọc
    private Set<Long> disliked(String userId) {
        return new HashSet<>(entities.createQuery("select r.story.id from Rating r where r.user.id = :u and r.score <= 2", Long.class)
                .setParameter("u", userId).getResultList());
    }

    private List<Story> stories(Set<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return entities.createQuery("select distinct s from Story s left join fetch s.categories where s.id in :ids", Story.class)
                .setParameter("ids", ids).getResultList();
    }

    private List<Recommendation> popular(Set<Long> skip, int limit, String reason) {
        List<Story> top = entities.createQuery("""
                        select s from Story s where s.deletedAt is null and s.isPublished = true
                        order by s.viewCount desc, s.id desc""", Story.class)
                .setMaxResults(limit + skip.size() + 5).getResultList();
        return top.stream().filter(s -> !skip.contains(s.getId())).limit(limit)
                .map(s -> new Recommendation(reading.storyItem(s), reason)).toList();
    }
}
