package com.yomii_app.backend.ai;

import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.ChapterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// Trợ lý AI trong lúc đọc truyện chữ. Mọi chức năng chỉ dùng các chương có số <= chương đang đọc
// (và người đọc mở được), nên không lộ nội dung phía sau.
//   AI1 tóm tắt vài chương gần nhất, AI2 hỏi đáp, AI4 giải nghĩa từ khó, AI5 thẻ nhân vật.
@Service
public class ReaderAiService {
    static final int RECAP_CHAPTERS = 3;
    static final int RECAP_CHARS = 6_000;
    // Hỏi đáp và nhân vật đọc nhiều chương hơn, cắt bớt để giới hạn số token
    static final int CONTEXT_CHAPTERS = 30;
    static final int CONTEXT_CHARS = 80_000;
    static final int CHAPTER_CHARS = 10_000;

    private static final String RECAP = """
            Bạn là trợ lý của ứng dụng đọc truyện Yomii. Viết tóm tắt tiếng Việt giúp người đọc nhớ lại truyện \
            trước khi đọc tiếp. Chỉ dựa vào nội dung được đưa, không bịa thêm, không đoán diễn biến sau. \
            Viết 4-7 gạch đầu dòng ngắn (bắt đầu bằng "- "), nêu nhân vật chính, sự việc quan trọng \
            và tình huống ở cuối chương cuối cùng. Không dùng markdown khác, không tiêu đề.""";
    private static final String ASK = """
            Bạn là trợ lý đọc truyện của Yomii. Trả lời câu hỏi của người đọc bằng tiếng Việt, ngắn gọn (tối đa 120 từ), \
            CHỈ dựa vào các chương được đưa (là những chương người đọc đã đọc tới). Không đoán hay tiết lộ diễn biến sau. \
            Trả lời tốt nhất theo những gì đã có: ví dụ hỏi nhân vật chính thì nêu các nhân vật nổi bật nhất tới lúc này. \
            Chỉ khi các chương hoàn toàn không có thông tin liên quan mới nói "Trong các chương bạn đã đọc chưa nhắc tới điều này." \
            Câu hỏi không liên quan tới truyện thì lịch sự từ chối. Không dùng markdown.""";
    private static final String CHARACTERS = """
            Bạn lập thẻ nhân vật cho người đọc truyện, CHỈ dựa vào các chương được đưa, không tiết lộ gì phía sau. \
            Chọn tối đa 12 nhân vật quan trọng nhất, xếp theo mức quan trọng. Trả về JSON đúng dạng: \
            {"characters":[{"name":"tên","role":"vai trò ngắn (vd: nhân vật chính, vợ anh Dậu)",\
            "about":"1-2 câu về nhân vật tới thời điểm này","relations":[{"name":"tên nhân vật khác","relation":"quan hệ"}]}]}. \
            Viết tiếng Việt.""";
    private static final String EXPLAIN = """
            Bạn giải nghĩa từ khó cho người đọc truyện tiếng Việt (từ Hán Việt, thành ngữ, từ cổ, từ địa phương, \
            tên đồ vật xưa...). Trả về JSON {"term":"cụm từ","meaning":"nghĩa ngắn gọn, 1-3 câu, theo đúng ngữ cảnh",\
            "detail":"tách nghĩa Hán Việt từng chữ hoặc nguồn gốc nếu có, không có thì để trống"}. Viết tiếng Việt.""";

    public record Recap(Long storyId, String storyTitle, Long fromNumber, Long toNumber, String summary) {}
    public record Answer(String question, String answer, Long upToNumber) {}
    public record Relation(String name, String relation) {}
    public record Character(String name, String role, String about, List<Relation> relations) {}
    public record Characters(Long upToNumber, List<Character> characters) {}
    public record Explanation(String term, String meaning, String detail) {}

    private final ChapterRepository chapters;
    private final ReadingApiService reading;
    private final GeminiClient gemini;
    private final AiQuota quota;
    private final AiCache<Object> cache = new AiCache<>(500);

    public ReaderAiService(ChapterRepository chapters, ReadingApiService reading, GeminiClient gemini, AiQuota quota) {
        this.chapters = chapters;
        this.reading = reading;
        this.gemini = gemini;
        this.quota = quota;
    }

    // ---------- AI1 ----------
    @Transactional(readOnly = true)
    public Recap recap(String viewerId, Long chapterId) {
        Chapter current = novelChapter(chapterId);
        List<Chapter> picked = readUpTo(viewerId, current, RECAP_CHAPTERS, Integer.MAX_VALUE, RECAP_CHARS, true);
        String summary = (String) cached("recap", picked, "", viewerId, () -> {
            String text = gemini.generate(RECAP, prompt(current.getStory(), picked, RECAP_CHARS, true), false);
            return text.length() > 2_000 ? text.substring(0, 2_000) + "…" : text;
        });
        return new Recap(current.getStory().getId(), current.getStory().getTitle(),
                picked.get(0).getChapterNumber(), picked.get(picked.size() - 1).getChapterNumber(), summary);
    }

    // ---------- AI2 ----------
    @Transactional(readOnly = true)
    public Answer ask(String viewerId, Long chapterId, String question) {
        String q = question == null ? "" : question.strip().replaceAll("\\s+", " ");
        if (q.isEmpty() || q.length() > 300) throw bad("Câu hỏi từ 1 đến 300 ký tự.");
        Chapter current = novelChapter(chapterId);
        List<Chapter> picked = readUpTo(viewerId, current, CONTEXT_CHAPTERS, CONTEXT_CHARS, CHAPTER_CHARS, false);
        String answer = (String) cached("ask", picked, q.toLowerCase(), viewerId, () -> {
            String text = gemini.generate(ASK, prompt(current.getStory(), picked, CHAPTER_CHARS, false)
                    + "\nCâu hỏi của người đọc: " + q, false);
            return text.length() > 1_500 ? text.substring(0, 1_500) + "…" : text;
        });
        return new Answer(q, answer, current.getChapterNumber());
    }

    // ---------- AI5 ----------
    @Transactional(readOnly = true)
    public Characters characters(String viewerId, Long chapterId) {
        Chapter current = novelChapter(chapterId);
        List<Chapter> picked = readUpTo(viewerId, current, CONTEXT_CHAPTERS, CONTEXT_CHARS, CHAPTER_CHARS, false);
        @SuppressWarnings("unchecked")
        List<Character> list = (List<Character>) cached("characters", picked, "", viewerId, () ->
                parseCharacters(gemini.generateJson(CHARACTERS, prompt(current.getStory(), picked, CHAPTER_CHARS, false))));
        return new Characters(current.getChapterNumber(), list);
    }

    static List<Character> parseCharacters(Object json) {
        List<Character> out = new ArrayList<>();
        Object list = json instanceof Map<?, ?> m ? m.get("characters") : json;
        if (!(list instanceof List<?> items)) throw new GeminiClient.AiException("AI trả lời sai định dạng.");
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> c) || text(c.get("name"), 60).isEmpty()) continue;
            List<Relation> relations = new ArrayList<>();
            if (c.get("relations") instanceof List<?> rs) {
                for (Object r : rs) {
                    if (r instanceof Map<?, ?> rel && !text(rel.get("name"), 60).isEmpty()) {
                        relations.add(new Relation(text(rel.get("name"), 60), text(rel.get("relation"), 80)));
                    }
                    if (relations.size() >= 6) break;
                }
            }
            out.add(new Character(text(c.get("name"), 60), text(c.get("role"), 80), text(c.get("about"), 300), relations));
            if (out.size() >= 12) break;
        }
        return out;
    }

    // ---------- AI4 ----------
    @Transactional(readOnly = true)
    public Explanation explain(String viewerId, Long chapterId, String term, String context) {
        String t = term == null ? "" : term.strip().replaceAll("\\s+", " ");
        if (t.isEmpty() || t.length() > 120) throw bad("Chọn từ hoặc câu từ 1 đến 120 ký tự.");
        Chapter current = novelChapter(chapterId);
        String around = context == null ? "" : context.strip();
        if (around.length() > 1_000) {
            int at = Math.max(0, around.indexOf(t));
            int from = Math.max(0, Math.min(at - 400, around.length() - 1_000));
            around = around.substring(from, Math.min(around.length(), from + 1_000));
        }
        String prompt = "Truyện: " + current.getStory().getTitle() + "\nĐoạn văn: " + around + "\nCần giải nghĩa: " + t;
        String key = "explain|" + current.getStory().getId() + "|" + t.toLowerCase() + "|" + around.hashCode();
        return (Explanation) cache.get(key, () -> {
            quota.take(viewerId, AiQuota.READER_PER_HOUR);
            Object json = call(() -> gemini.generateJson(EXPLAIN, prompt));
            if (!(json instanceof Map<?, ?> m) || text(m.get("meaning"), 600).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Chưa giải nghĩa được, thử lại sau nhé.");
            }
            String shown = text(m.get("term"), 120);
            return new Explanation(shown.isEmpty() ? t : shown, text(m.get("meaning"), 600), text(m.get("detail"), 600));
        });
    }

    // ---------- Dùng chung ----------
    private Chapter novelChapter(Long chapterId) {
        if (!gemini.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trợ lý AI chưa bật.");
        Chapter current = reading.visibleChapter(chapterId);
        if (!"NOVEL".equals(current.getStory().getType())) throw bad("Trợ lý AI chỉ có cho truyện chữ.");
        return current;
    }

    // Các chương tính ngược từ chương đang đọc: đã đăng, có nội dung, người này mở được
    private List<Chapter> readUpTo(String viewerId, Chapter current, int maxChapters, int budget, int perChapter, boolean fromEnd) {
        List<Chapter> picked = new ArrayList<>();
        int used = 0;
        List<Chapter> all = chapters.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(current.getStory().getId());
        for (int i = all.size() - 1; i >= 0 && picked.size() < maxChapters; i--) {
            Chapter c = all.get(i);
            if (c.getChapterNumber() > current.getChapterNumber() || !Boolean.TRUE.equals(c.getPublished())) continue;
            if (c.getContent() == null || c.getContent().isBlank()) continue;
            if (c.isPaidNow() && !reading.unlocked(viewerId, c.getId())) continue;
            int size = Math.min(perChapter, c.getContent().strip().length());
            if (!picked.isEmpty() && used + size > budget) break;
            used += size;
            picked.add(0, c);
        }
        if (picked.isEmpty()) throw bad("Chưa có nội dung để AI đọc.");
        return picked;
    }

    private static String prompt(Story story, List<Chapter> picked, int perChapter, boolean keepEnd) {
        StringBuilder out = new StringBuilder("Truyện: ").append(story.getTitle()).append("\n\n");
        for (Chapter c : picked) {
            String text = c.getContent().strip();
            if (text.length() > perChapter) {
                text = keepEnd ? "…" + text.substring(text.length() - perChapter) : text.substring(0, perChapter) + "…";
            }
            out.append("### Chương ").append(c.getChapterNumber())
                    .append(c.getTitle() == null || c.getTitle().isBlank() ? "" : ": " + c.getTitle())
                    .append("\n").append(text).append("\n\n");
        }
        return out.toString();
    }

    // Kết quả lưu theo đúng các chương đã dùng (và lần sửa cuối), sửa chương thì AI viết lại
    private Object cached(String kind, List<Chapter> picked, String extra, String viewerId, Supplier<Object> compute) {
        StringBuilder key = new StringBuilder(kind).append('|').append(extra).append('|');
        picked.forEach(c -> key.append(c.getId()).append('@').append(c.getUpdateAt()).append(','));
        return cache.get(key.toString(), () -> {
            quota.take(viewerId, AiQuota.READER_PER_HOUR);
            return call(compute);
        });
    }

    private static <T> T call(Supplier<T> work) {
        try {
            return work.get();
        } catch (GeminiClient.AiException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI đang bận, thử lại sau nhé.");
        }
    }

    static String text(Object value, int max) {
        String s = value == null ? "" : String.valueOf(value).strip();
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
