package com.yomii_app.backend.ai;

import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.StoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// AI3: tìm truyện bằng mô tả ("ngôn tình hài, nữ chính mạnh, đã hoàn thành").
// Đưa danh mục truyện đang hiện cho AI chọn; AI chỉ được chọn trong danh mục đó.
@Service
public class StoryFinderService {
    static final int CATALOG = 300;
    static final int RESULTS = 8;

    private static final String SYSTEM = """
            Bạn giúp người đọc tìm truyện trong kho của ứng dụng Yomii. Chỉ chọn truyện có trong danh mục được đưa \
            (theo id), phù hợp nhất với mô tả của người đọc, tối đa 8 truyện, xếp theo mức phù hợp. \
            Không có truyện nào hợp thì trả danh sách rỗng. Trả về JSON đúng dạng \
            {"results":[{"id":123,"reason":"lý do ngắn tiếng Việt, tối đa 20 từ"}]}.""";

    public record Match(StoryItem story, String reason) {}
    public record Result(String query, List<Match> matches) {}

    private final StoryRepository stories;
    private final ReadingApiService reading;
    private final GeminiClient gemini;
    private final AiQuota quota;
    private final AiCache<List<Map.Entry<Long, String>>> cache = new AiCache<>(200);

    public StoryFinderService(StoryRepository stories, ReadingApiService reading, GeminiClient gemini, AiQuota quota) {
        this.stories = stories;
        this.reading = reading;
        this.gemini = gemini;
        this.quota = quota;
    }

    @Transactional(readOnly = true)
    public Result find(String viewerId, String query) {
        if (!gemini.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tìm bằng AI chưa bật.");
        String q = query == null ? "" : query.strip().replaceAll("\\s+", " ");
        if (q.length() < 3 || q.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mô tả từ 3 đến 200 ký tự.");
        }
        Map<Long, Story> visible = stories.findByDeletedAtIsNull().stream()
                .filter(s -> Boolean.TRUE.equals(s.getPublished()))
                .sorted(Comparator.comparing((Story s) -> s.getViewCount() == null ? 0 : s.getViewCount()).reversed())
                .limit(CATALOG)
                .collect(Collectors.toMap(Story::getId, s -> s, (a, b) -> a, LinkedHashMap::new));
        StringBuilder catalog = new StringBuilder();
        visible.values().forEach(s -> catalog.append(line(s)).append('\n'));
        String key = q.toLowerCase() + "|" + catalog.toString().hashCode();
        List<Map.Entry<Long, String>> picked = cache.get(key, () -> {
            quota.take(viewerId, AiQuota.READER_PER_HOUR);
            try {
                return parse(gemini.generateJson(SYSTEM, "Danh mục truyện (id | tên | loại | trạng thái | thể loại | tác giả | giới thiệu):\n"
                        + catalog + "\nMô tả của người đọc: " + q));
            } catch (GeminiClient.AiException e) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI đang bận, thử lại sau nhé.");
            }
        });
        List<Match> matches = new ArrayList<>();
        for (var entry : picked) {
            Story story = visible.get(entry.getKey());
            // Bỏ id AI tự bịa hoặc truyện vừa bị ẩn
            if (story != null) matches.add(new Match(reading.storyItem(story), entry.getValue()));
        }
        return new Result(q, matches);
    }

    static String line(Story s) {
        String categories = s.getCategories().stream()
                .filter(c -> c.getDeletedAt() == null && Boolean.TRUE.equals(c.getStatus()))
                .map(c -> c.getName()).collect(Collectors.joining(", "));
        String about = s.getDescription() == null ? "" : s.getDescription().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip();
        if (about.length() > 200) about = about.substring(0, 200) + "…";
        return s.getId() + " | " + s.getTitle() + " | " + ("COMIC".equals(s.getType()) ? "truyện tranh" : "truyện chữ")
                + " | " + (s.getStatus() == null ? "" : s.getStatus()) + " | " + categories
                + " | " + (s.getAuthorName() == null ? "" : s.getAuthorName()) + " | " + about;
    }

    static List<Map.Entry<Long, String>> parse(Object json) {
        Object list = json instanceof Map<?, ?> m ? m.get("results") : json;
        if (!(list instanceof List<?> items)) throw new GeminiClient.AiException("AI trả lời sai định dạng.");
        Map<Long, String> out = new LinkedHashMap<>();
        for (Object item : items) {
            if (item instanceof Map<?, ?> r && r.get("id") != null) {
                try {
                    long id = Long.parseLong(String.valueOf(r.get("id")).strip());
                    out.putIfAbsent(id, ReaderAiService.text(r.get("reason"), 160));
                } catch (NumberFormatException ignored) {
                    // AI ghi id sai thì bỏ
                }
            }
            if (out.size() >= RESULTS) break;
        }
        return List.copyOf(out.entrySet());
    }
}
