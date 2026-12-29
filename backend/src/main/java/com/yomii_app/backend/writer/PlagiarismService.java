package com.yomii_app.backend.writer;

import com.yomii_app.backend.entity.Chapter;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

// Phát hiện chương chép từ truyện khác: lấy vài câu dài, đặc trưng trong chương rồi tìm nguyên văn ở chương
// của các truyện khác. Không cần AI, chạy được trên mọi CSDL (dùng like, có thoát ký tự đặc biệt).
@Service
public class PlagiarismService {
    static final int SAMPLES = 12;
    static final int MIN_SENTENCE = 50;
    static final int MAX_SENTENCE = 300;
    // Báo khi ít nhất 2 câu trùng và chiếm từ 20% số câu lấy mẫu
    static final int MIN_HITS = 2;
    static final int MIN_PERCENT = 20;

    public record Match(Long storyId, String storyTitle, Long chapterId, Long chapterNumber, int percent, String sample) {}
    public record Result(int sampled, List<Match> matches) {
        public boolean flagged() { return !matches.isEmpty(); }
    }

    private final EntityManager entities;

    public PlagiarismService(EntityManager entities) {
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    public Result check(Chapter chapter) {
        if (chapter == null || chapter.getStory() == null) return new Result(0, List.of());
        List<String> samples = samples(chapter.getContent());
        if (samples.size() < 3) return new Result(samples.size(), List.of());
        Map<Long, Integer> hits = new HashMap<>();
        Map<Long, String> firstSample = new HashMap<>();
        Map<Long, Chapter> found = new HashMap<>();
        for (String sentence : samples) {
            List<Chapter> same = entities.createQuery("""
                            select c from Chapter c join fetch c.story s
                            where s.id <> :story and c.deletedAt is null and s.deletedAt is null
                              and c.content is not null and c.content like :text escape '!'""", Chapter.class)
                    .setParameter("story", chapter.getStory().getId())
                    .setParameter("text", "%" + sentence.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%")
                    .setMaxResults(10).getResultList();
            for (Chapter c : same) {
                hits.merge(c.getId(), 1, Integer::sum);
                firstSample.putIfAbsent(c.getId(), sentence);
                found.put(c.getId(), c);
            }
        }
        List<Match> matches = new ArrayList<>();
        hits.forEach((id, count) -> {
            int percent = Math.round(count * 100f / samples.size());
            if (count >= MIN_HITS && percent >= MIN_PERCENT) {
                Chapter c = found.get(id);
                matches.add(new Match(c.getStory().getId(), c.getStory().getTitle(), c.getId(), c.getChapterNumber(), percent,
                        firstSample.get(id)));
            }
        });
        matches.sort(Comparator.comparingInt(Match::percent).reversed());
        return new Result(samples.size(), matches.size() > 5 ? matches.subList(0, 5) : matches);
    }

    // Các câu đủ dài, không lặp, rải đều trong chương
    static List<String> samples(String content) {
        if (content == null || content.isBlank()) return List.of();
        LinkedHashSet<String> sentences = new LinkedHashSet<>();
        for (String part : content.split("(?<=[.!?…])\\s+|\\n+")) {
            String s = part.strip();
            if (s.length() >= MIN_SENTENCE && s.length() <= MAX_SENTENCE) sentences.add(s);
        }
        List<String> all = new ArrayList<>(sentences);
        if (all.size() <= SAMPLES) return all;
        List<String> picked = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) picked.add(all.get(i * all.size() / SAMPLES));
        return picked;
    }
}
