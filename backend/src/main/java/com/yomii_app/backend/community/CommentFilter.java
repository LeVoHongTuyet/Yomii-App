package com.yomii_app.backend.community;

import com.yomii_app.backend.entity.BannedWord;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// GA14: lọc từ cấm. Khớp cả từ/cụm từ, không phân biệt hoa thường.
@Service
public class CommentFilter {
    private final EntityManager entities;
    private volatile List<Pattern> patterns;

    public CommentFilter(EntityManager entities) {
        this.entities = entities;
    }

    static Pattern pattern(String word) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word.toLowerCase(Locale.ROOT)) + "(?![\\p{L}\\p{N}])");
    }

    private List<Pattern> patterns() {
        List<Pattern> current = patterns;
        if (current == null) {
            current = entities.createQuery("select w.word from BannedWord w", String.class).getResultList().stream()
                    .map(CommentFilter::pattern).toList();
            patterns = current;
        }
        return current;
    }

    public boolean blocked(String content) {
        if (content == null || content.isBlank()) return false;
        String text = content.toLowerCase(Locale.ROOT);
        return patterns().stream().anyMatch(p -> p.matcher(text).find());
    }

    // ---------- Admin ----------
    @Transactional(readOnly = true)
    public List<BannedWord> words() {
        return entities.createQuery("select w from BannedWord w order by w.word", BannedWord.class).getResultList();
    }

    @Transactional
    public int add(String raw, String actor) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Vui lòng nhập từ cần chặn.");
        int added = 0;
        // Nhập nhiều từ một lần, mỗi dòng hoặc mỗi dấu phẩy một từ
        for (String part : raw.split("[,\\n\\r]+")) {
            String word = part.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            if (word.isEmpty()) continue;
            if (word.length() > 60) throw new IllegalArgumentException("Mỗi từ tối đa 60 ký tự.");
            long exists = entities.createQuery("select count(w) from BannedWord w where w.word = :w", Long.class)
                    .setParameter("w", word).getSingleResult();
            if (exists > 0) continue;
            entities.persist(new BannedWord(word, actor));
            entities.flush();
            added++;
        }
        patterns = null;
        return added;
    }

    @Transactional
    public void remove(Long id) {
        BannedWord word = entities.find(BannedWord.class, id);
        if (word == null) throw new IllegalArgumentException("Không tìm thấy từ cấm.");
        entities.remove(word);
        patterns = null;
    }
}
