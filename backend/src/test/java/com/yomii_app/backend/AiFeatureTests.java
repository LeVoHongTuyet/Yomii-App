package com.yomii_app.backend;

import com.yomii_app.backend.ai.AiCommentModerator;
import com.yomii_app.backend.ai.GeminiClient;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Report;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.payment.CoinSettings;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// AI1 tóm tắt phần đã đọc, AA1 kiểm duyệt bình luận bằng AI. Gemini được giả lập, không gọi thật.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:aifeatures;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class AiFeatureTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired EntityManager entities;
    @Autowired CoinSettings settings;
    @Autowired AiCommentModerator moderator;
    @MockitoBean GeminiClient gemini;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        settings.clearCache();
        when(gemini.enabled()).thenReturn(true);
    }

    @AfterEach void reset() {
        settings.clearCache();
    }

    private static String json(String text) {
        return text.replace('\'', '"');
    }

    private String register(String name) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','email':'" + name + "@example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','password':'example-pass-1'}")))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(match.find());
        return "Bearer " + match.group(1);
    }

    private Story story(String title, String type) {
        Story story = new Story();
        story.setTitle(title);
        story.setType(type);
        story.setPublished(true);
        story.setStatus("Đang cập nhật");
        story.setAuthorName("Tác giả");
        story.setDescription("Giới thiệu");
        return stories.saveAndFlush(story);
    }

    private Chapter chapter(Story story, long number) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Tên " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung riêng của chương số " + number + ".");
        chapter.setPublished(true);
        chapter.setPublishedAt(LocalDateTime.now().minusDays(1));
        return chapters.saveAndFlush(chapter);
    }

    @Test
    void recapUsesOnlyChaptersUpToTheCurrentOne() throws Exception {
        Story story = story("Truyện tóm tắt", "NOVEL");
        Chapter fourth = null;
        for (long n = 1; n <= 5; n++) {
            Chapter c = chapter(story, n);
            if (n == 4) fourth = c;
        }
        when(gemini.generate(anyString(), anyString(), eq(false))).thenReturn("- Tóm tắt thử");
        String token = register("ai_reader");

        mvc.perform(get("/api/v1/profile/recap/" + fourth.getId()).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromNumber").value(2))
                .andExpect(jsonPath("$.toNumber").value(4))
                .andExpect(jsonPath("$.summary").value("- Tóm tắt thử"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(gemini).generate(anyString(), prompt.capture(), eq(false));
        assertTrue(prompt.getValue().contains("chương số 4"));
        assertFalse(prompt.getValue().contains("chương số 5"), "không được lộ chương sau");
        assertFalse(prompt.getValue().contains("chương số 1."), "chỉ lấy 3 chương gần nhất");

        // Gọi lại cùng chương thì dùng bản đã lưu, không gọi AI lần nữa
        mvc.perform(get("/api/v1/profile/recap/" + fourth.getId()).header("Authorization", token))
                .andExpect(status().isOk());
        verify(gemini, times(1)).generate(anyString(), anyString(), eq(false));

        // Chưa đăng nhập thì không dùng được; truyện tranh không có tóm tắt
        mvc.perform(get("/api/v1/profile/recap/" + fourth.getId())).andExpect(status().isUnauthorized());
        Chapter comic = chapter(story("Truyện tranh", "COMIC"), 1);
        mvc.perform(get("/api/v1/profile/recap/" + comic.getId()).header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aiHidesToxicCommentsAndKeepsCleanOnes() throws Exception {
        Story story = story("Truyện bình luận", "NOVEL");
        String token = register("ai_commenter");
        when(gemini.generate(anyString(), contains("đ.ồ n.g.u"), eq(true)))
                .thenReturn("{\"verdict\":\"TOXIC\",\"reason\":\"Chửi người khác\"}");
        when(gemini.generate(anyString(), contains("hay quá"), eq(true)))
                .thenReturn("{\"verdict\":\"OK\",\"reason\":\"\"}");

        Long bad = postComment(token, story, "đ.ồ n.g.u");
        Long good = postComment(token, story, "Truyện hay quá");
        moderator.review(bad);
        moderator.review(good);
        entities.flush();
        entities.clear();

        Comment hidden = entities.find(Comment.class, bad);
        assertFalse(hidden.getStatus());
        assertTrue(hidden.getFlagged());
        assertEquals("AI: xúc phạm - Chửi người khác", hidden.getModerationNote());
        Comment shown = entities.find(Comment.class, good);
        assertTrue(shown.getStatus());
        assertFalse(shown.getFlagged());

        // Lỗi AI thì giữ nguyên bình luận
        when(gemini.generate(anyString(), contains("lỗi mạng"), eq(true))).thenThrow(new GeminiClient.AiException("x"));
        Long kept = postComment(token, story, "thử lỗi mạng");
        moderator.review(kept);
        entities.flush();
        entities.clear();
        assertTrue(entities.find(Comment.class, kept).getStatus());

        mvc.perform(get("/admin/comments").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("AI: xúc phạm - Chửi người khác")));
    }

    private Long postComment(String token, Story story, String text) throws Exception {
        String body = mvc.perform(post("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'" + text + "'}")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"id\":(\\d+)").matcher(body);
        assertTrue(match.find());
        return Long.valueOf(match.group(1));
    }

    @Test
    void adminCanToggleAndTryAiModeration() throws Exception {
        when(gemini.generate(anyString(), anyString(), eq(true)))
                .thenReturn("{\"verdict\":\"SPAM\",\"reason\":\"Quảng cáo\"}");
        mvc.perform(post("/admin/banned-words/ai").param("on", "false").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertFalse(settings.aiModeration());
        assertFalse(moderator.enabled());
        mvc.perform(post("/admin/banned-words/ai").param("on", "true").with(user("admin").roles("ADMIN")).with(csrf()));
        assertTrue(settings.aiModeration());

        mvc.perform(post("/admin/banned-words/ai-test").param("text", "vào web abc nhận quà")
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(result -> assertEquals("SPAM",
                        ((AiCommentModerator.Verdict) result.getFlashMap().get("aiVerdict")).label()));

        var verdict = AiCommentModerator.parse("{\"verdict\": \"spoiler\", \"reason\": \"Lộ \\\"kết\\\" truyện\"}");
        assertEquals("SPOILER", verdict.label());
        assertEquals("Lộ \"kết\" truyện", verdict.reason());
        assertFalse(AiCommentModerator.parse("không phải json").hide());
    }

    @Test
    void readerAssistantOnlyReadsChaptersUpToTheCurrentOne() throws Exception {
        Story story = story("Truyện trợ lý", "NOVEL");
        Chapter second = null;
        for (long n = 1; n <= 3; n++) {
            Chapter c = chapter(story, n);
            if (n == 2) second = c;
        }
        String token = register("ai_helper");
        when(gemini.generate(anyString(), anyString(), eq(false))).thenReturn("Chưa nhắc tới.");
        mvc.perform(post("/api/v1/ai/chapters/" + second.getId() + "/ask").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'question':'Ai là nhân vật chính?'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Chưa nhắc tới."))
                .andExpect(jsonPath("$.upToNumber").value(2));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(gemini).generate(anyString(), prompt.capture(), eq(false));
        assertTrue(prompt.getValue().contains("chương số 1") && prompt.getValue().contains("chương số 2"));
        assertFalse(prompt.getValue().contains("chương số 3"), "không được lộ chương sau");
        assertTrue(prompt.getValue().contains("Ai là nhân vật chính?"));

        when(gemini.generateJson(anyString(), anyString())).thenReturn(java.util.Map.of("characters", java.util.List.of(
                java.util.Map.of("name", "Anh Dậu", "role", "chồng chị Dậu", "about", "Nông dân nghèo.",
                        "relations", java.util.List.of(java.util.Map.of("name", "Chị Dậu", "relation", "vợ"))),
                java.util.Map.of("role", "thiếu tên nên bị bỏ"))));
        mvc.perform(get("/api/v1/ai/chapters/" + second.getId() + "/characters").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characters.length()").value(1))
                .andExpect(jsonPath("$.characters[0].relations[0].name").value("Chị Dậu"));

        when(gemini.generateJson(anyString(), contains("sưu thuế"))).thenReturn(java.util.Map.of(
                "term", "sưu thuế", "meaning", "Thuế thân và lao dịch thời xưa.", "detail", ""));
        mvc.perform(post("/api/v1/ai/chapters/" + second.getId() + "/explain").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'term':'sưu thuế','context':'Mùa sưu thuế đến.'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meaning").value("Thuế thân và lao dịch thời xưa."));
        // Câu hỏi rỗng và lỗi AI trả thông báo dễ hiểu
        mvc.perform(post("/api/v1/ai/chapters/" + second.getId() + "/ask").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'question':'   '}")))
                .andExpect(status().isBadRequest());
        when(gemini.generate(anyString(), contains("lỗi"), eq(false))).thenThrow(new GeminiClient.AiException("x"));
        mvc.perform(post("/api/v1/ai/chapters/" + second.getId() + "/ask").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'question':'thử lỗi'}")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("AI đang bận, thử lại sau nhé."));
    }

    @Test
    void storyFinderKeepsOnlyStoriesFromTheCatalog() throws Exception {
        Story sad = story("Truyện buồn", "NOVEL");
        Story hidden = story("Truyện ẩn", "NOVEL");
        hidden.setPublished(false);
        stories.saveAndFlush(hidden);
        when(gemini.generateJson(anyString(), anyString())).thenReturn(java.util.Map.of("results", java.util.List.of(
                java.util.Map.of("id", 999_999, "reason", "id bịa"),
                java.util.Map.of("id", hidden.getId(), "reason", "truyện ẩn"),
                java.util.Map.of("id", sad.getId(), "reason", "Buồn đúng ý"))));
        String token = register("ai_finder");
        mvc.perform(post("/api/v1/ai/stories/find").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'query':'truyện buồn'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matches.length()").value(1))
                .andExpect(jsonPath("$.matches[0].story.id").value(sad.getId()))
                .andExpect(jsonPath("$.matches[0].reason").value("Buồn đúng ý"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(gemini).generateJson(anyString(), prompt.capture());
        assertFalse(prompt.getValue().contains("Truyện ẩn"), "truyện chưa đăng không vào danh mục");
        mvc.perform(post("/api/v1/ai/stories/find").contentType(MediaType.APPLICATION_JSON).content(json("{'query':'truyện buồn'}")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminAssistantSuggestsButNeverSaves() throws Exception {
        com.yomii_app.backend.entity.Category drama = new com.yomii_app.backend.entity.Category();
        drama.setName("Chính kịch");
        drama.setSlug("chinh-kich");
        drama.setStatus(true);
        entities.persist(drama);
        entities.flush();
        when(gemini.generateJson(contains("biên tập viên"), anyString())).thenReturn(java.util.Map.of(
                "description", "x".repeat(400), "categoryIds", java.util.List.of(drama.getId(), 123_456), "tags", java.util.List.of("Buồn", "buồn", "làng quê")));
        mvc.perform(post("/admin/ai/content/story").with(user("editor").roles("EDITOR")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'title':'Truyện mới','type':'NOVEL'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description", hasLength(255)))
                .andExpect(jsonPath("$.categoryIds.length()").value(1))
                .andExpect(jsonPath("$.categoryNames[0]").value("Chính kịch"))
                .andExpect(jsonPath("$.tags.length()").value(2));

        // AA3: lỗi cơ bản tìm được cả khi AI không báo gì
        Story story = story("Truyện soát lỗi", "NOVEL");
        chapter(story, 1);
        when(gemini.generateJson(contains("soát lỗi"), anyString())).thenReturn(java.util.Map.of(
                "summary", "Có lỗi chính tả.", "issues", java.util.List.of(java.util.Map.of("type", "spelling", "text", "nhửng", "suggestion", "những"))));
        String repeated = "Đoạn văn này dài hơn bốn mươi ký tự để được coi là một đoạn.";
        mvc.perform(post("/admin/ai/content/chapter").with(user("editor").roles("EDITOR")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storyId\":" + story.getId() + ",\"chapterNumber\":2,\"content\":\"" + repeated + "\\n" + repeated + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Có lỗi chính tả."))
                .andExpect(jsonPath("$.issues[*].type", hasItems("short", "repeat", "spelling")));
        // AI lỗi thì vẫn trả các lỗi cơ bản
        when(gemini.generateJson(contains("soát lỗi"), anyString())).thenThrow(new GeminiClient.AiException("x"));
        mvc.perform(post("/admin/ai/content/chapter").with(user("editor").roles("EDITOR")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"storyId\":" + story.getId() + ",\"content\":\"Chương ngắn.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary", containsString("AI chưa kiểm tra")))
                .andExpect(jsonPath("$.issues[0].type").value("short"));

        // AA4, AA5 chỉ đúng vai trò mới dùng được
        register("ai_reporter");
        Report report = new Report();
        report.setReporter(entities.createQuery("select u from User u where u.username = 'ai_reporter'",
                com.yomii_app.backend.entity.User.class).getSingleResult());
        report.setStory(story);
        report.setReason("Nội dung không phù hợp");
        entities.persist(report);
        entities.flush();
        when(gemini.generateJson(contains("báo cáo vi phạm"), anyString())).thenReturn(java.util.Map.of(
                "summary", "Báo cáo chung chung.", "action", "dismiss", "reason", "Không thấy vi phạm"));
        mvc.perform(post("/admin/ai/reports/" + report.getId()).with(user("mod").roles("MODERATOR")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("dismiss"))
                .andExpect(jsonPath("$.actionLabel").value("Bỏ qua"));
        mvc.perform(post("/admin/ai/reports/" + report.getId()).with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().isForbidden());
        when(gemini.generate(contains("báo cáo tuần"), anyString(), eq(false))).thenReturn("Tuần này yên ả.");
        mvc.perform(post("/admin/ai/weekly").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Tuần này yên ả."))
                .andExpect(jsonPath("$.numbers['Lượt xem']").exists());
        mvc.perform(post("/admin/ai/weekly").with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().isForbidden());
        // AI chỉ gợi ý: báo cáo vẫn chờ xử lý
        entities.flush();
        entities.clear();
        assertEquals(Report.PENDING, entities.find(Report.class, report.getId()).getStatus());
    }
}
