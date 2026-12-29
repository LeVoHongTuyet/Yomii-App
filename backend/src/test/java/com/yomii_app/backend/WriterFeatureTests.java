package com.yomii_app.backend;

import com.yomii_app.backend.ai.GeminiClient;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Người đọc tự đăng truyện chữ: đăng ký bút danh, viết, gửi duyệt, admin duyệt/trả lại/khóa quyền
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:writerfeatures;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class WriterFeatureTests {
    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @Autowired com.yomii_app.backend.community.CommentFilter bannedWords;
    @MockitoBean GeminiClient gemini;
    MockMvc mvc;
    Long category;
    static final tools.jackson.databind.json.JsonMapper MAPPER = tools.jackson.databind.json.JsonMapper.builder().build();

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Category c = new Category();
        c.setName("Học đường");
        c.setSlug("hoc-duong-" + System.nanoTime());
        c.setStatus(true);
        entities.persist(c);
        entities.flush();
        category = c.getId();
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

    private long id(String body) {
        var m = Pattern.compile("\"id\":(\\d+)").matcher(body);
        assertTrue(m.find());
        return Long.parseLong(m.group(1));
    }

    private String writer(String name, String pen) throws Exception {
        String token = register(name);
        mvc.perform(post("/api/v1/writer/register").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'penName':'" + pen + "','agreed':true}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.writer").value(true))
                .andExpect(jsonPath("$.penName").value(pen));
        return token;
    }

    private long draftStory(String token, String title) throws Exception {
        String body = mvc.perform(post("/api/v1/writer/stories").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'" + title + "','description':'Truyện về tuổi học trò','categoryIds':[" + category + "]}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review").value("DRAFT"))
                .andExpect(jsonPath("$.published").value(false))
                .andReturn().getResponse().getContentAsString();
        return id(body);
    }

    private long chapter(String token, long storyId, int length) throws Exception {
        String body = mvc.perform(post("/api/v1/writer/stories/" + storyId + "/chapters").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Mở đầu','content':'" + "a".repeat(length) + "'}")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return id(body);
    }

    @Test
    void registerNeedsAgreementAndUniquePenName() throws Exception {
        String token = register("w_reader");
        mvc.perform(get("/api/v1/writer/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.writer").value(false));
        // Chưa là tác giả thì chưa tạo truyện được
        mvc.perform(post("/api/v1/writer/stories").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Thử'}")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/writer/register").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'penName':'Mây Trắng','agreed':false}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("điều khoản")));
        writer("w_first", "Mây Trắng");
        // Trùng bút danh (không phân biệt hoa thường, dấu) hoặc trùng tên tác giả đã có thì bị chặn
        mvc.perform(post("/api/v1/writer/register").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'penName':'mây trắng','agreed':true}")))
                .andExpect(status().isBadRequest());
        Story classic = new Story();
        classic.setTitle("Lão Hạc");
        classic.setAuthorName("Nam Cao");
        classic.setPublished(true);
        entities.persist(classic);
        entities.flush();
        mvc.perform(get("/api/v1/stories/" + classic.getId())).andExpect(jsonPath("$.story.byWriter").value(false));
        mvc.perform(post("/api/v1/writer/register").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'penName':'Nam Cao','agreed':true}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("đã có người dùng")));
    }

    @Test
    void storyStaysHiddenUntilAdminApproves() throws Exception {
        String token = writer("w_author", "Bút Chì");
        long story = draftStory(token, "Mùa hạ cuối");
        // Chương quá ngắn thì chưa gửi duyệt được
        chapter(token, story, 100);
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("300")));
        long ch2 = chapter(token, story, 400);
        mvc.perform(get("/api/v1/writer/stories/" + story + "/chapters").header("Authorization", token))
                .andExpect(jsonPath("$[1].number").value(2))
                .andExpect(jsonPath("$[1].length").value(400));
        // Người khác không thấy, không sửa được truyện của mình
        String other = writer("w_other", "Bút Mực");
        mvc.perform(get("/api/v1/writer/stories/" + story).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/writer/chapters/" + ch2).header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'content':'x'}"))).andExpect(status().isNotFound());
        // Bản nháp chưa hiện cho người đọc
        mvc.perform(get("/api/v1/stories/" + story)).andExpect(status().isNotFound());

        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review").value("PENDING"))
                .andExpect(jsonPath("$.pendingChapters").value(1));
        // Đang chờ duyệt thì không sửa được
        mvc.perform(put("/api/v1/writer/stories/" + story).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'title':'Đổi tên'}"))).andExpect(status().isBadRequest());

        // Trang duyệt: biên tập viên thấy, kiểm duyệt viên không vào được
        mvc.perform(get("/admin/writers").with(user("editor").roles("EDITOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mùa hạ cuối")));
        mvc.perform(get("/admin/writers").with(user("mod").roles("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/writers/stories/" + story).with(user("editor").roles("EDITOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Bút Chì")));
        mvc.perform(get("/admin/writers/chapters/" + ch2).with(user("editor").roles("EDITOR")))
                .andExpect(status().isOk());

        // Trả lại phải có lý do
        mvc.perform(post("/admin/writers/stories/" + story + "/reject").with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(flash().attribute("formError", containsString("lý do")));
        mvc.perform(post("/admin/writers/stories/" + story + "/reject").param("note", "Mô tả quá ngắn")
                        .with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/v1/writer/stories/" + story).header("Authorization", token))
                .andExpect(jsonPath("$.review").value("REJECTED"))
                .andExpect(jsonPath("$.reviewNote").value("Mô tả quá ngắn"));

        // Gửi lại rồi được duyệt: truyện và chương hiện cho mọi người, tác giả nhận thông báo
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/admin/writers/stories/" + story + "/approve").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(flash().attribute("successMessage", containsString("Mùa hạ cuối")));
        mvc.perform(get("/api/v1/stories/" + story))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.story.authorName").value("Bút Chì"))
                .andExpect(jsonPath("$.story.byWriter").value(true));
        mvc.perform(get("/api/v1/chapters/" + ch2)).andExpect(status().isOk());
        entities.flush();
        long notices = entities.createQuery("select count(n) from Notice n where n.kind = :k", Long.class)
                .setParameter("k", Notice.WRITER).getSingleResult();
        assertEquals(2, notices, "trả lại + duyệt");

        // Sửa chương đã đăng: chương ẩn chờ duyệt lại
        mvc.perform(put("/api/v1/writer/chapters/" + ch2).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Mở đầu','content':'" + "b".repeat(500) + "'}")))
                .andExpect(jsonPath("$.review").value("DRAFT"))
                .andExpect(jsonPath("$.published").value(false));
        mvc.perform(get("/api/v1/chapters/" + ch2)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/writer/chapters/" + ch2 + "/submit").header("Authorization", token))
                .andExpect(jsonPath("$.review").value("PENDING"));
        mvc.perform(post("/admin/writers/chapters/" + ch2 + "/approve").with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(flash().attribute("successMessage", containsString("chương 2")));
        mvc.perform(get("/api/v1/chapters/" + ch2)).andExpect(status().isOk());
        // Truyện đã đăng thì không tự xóa được
        mvc.perform(delete("/api/v1/writer/stories/" + story).header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/writer/me").header("Authorization", token))
                .andExpect(jsonPath("$.stats.published").value(1));
    }

    @Test
    void bannedWriterCannotPostAndLimitsApply() throws Exception {
        String token = writer("w_banned", "Gió Lạ");
        long story = draftStory(token, "Một");
        draftStory(token, "Hai");
        draftStory(token, "Ba");
        mvc.perform(post("/api/v1/writer/stories").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Bốn'}")))
                .andExpect(status().isTooManyRequests());
        // Từ cấm trong tên truyện bị chặn
        bannedWords.add("tục tĩu", "admin");
        mvc.perform(put("/api/v1/writer/stories/" + story).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Chuyện tục tĩu'}")))
                .andExpect(status().isBadRequest());

        String userId = entities.createQuery("select u.id from User u where u.username = 'w_banned'", String.class).getSingleResult();
        mvc.perform(post("/admin/writers/" + userId + "/ban").param("on", "true").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(flash().attribute("successMessage", containsString("Gió Lạ")));
        mvc.perform(post("/api/v1/writer/stories/" + story + "/chapters").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'x'}")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("khóa")));
        mvc.perform(get("/admin/writers").param("tab", "writers").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Đã khóa")));
        // Xóa truyện nháp: chuyển vào thùng rác
        mvc.perform(post("/admin/writers/" + userId + "/ban").param("on", "false").with(user("admin").roles("ADMIN")).with(csrf()));
        mvc.perform(delete("/api/v1/writer/stories/" + story).header("Authorization", token)).andExpect(status().isNoContent());
        entities.flush();
        entities.clear();
        assertNotNull(entities.find(Story.class, story).getDeletedAt());
        User u = entities.find(User.class, userId);
        assertFalse(u.isWriterBanned());
    }

    @Test
    void aiCheckOnlyForOwnChapter() throws Exception {
        String token = writer("w_ai", "Sương Sớm");
        long story = draftStory(token, "Truyện AI");
        long ch = chapter(token, story, 50);
        when(gemini.enabled()).thenReturn(true);
        when(gemini.generateJson(anyString(), anyString())).thenReturn(java.util.Map.of("summary", "Ổn.", "issues", java.util.List.of()));
        mvc.perform(post("/api/v1/writer/chapters/" + ch + "/check").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'Nội dung ngắn.'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Ổn."))
                .andExpect(jsonPath("$.issues[0].type").value("short"));
        String other = writer("w_ai2", "Sương Chiều");
        mvc.perform(post("/api/v1/writer/chapters/" + ch + "/check").header("Authorization", other)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        Chapter saved = entities.find(Chapter.class, ch);
        assertEquals("DRAFT", saved.getReview());
    }

    @Autowired com.yomii_app.backend.service.ChapterScheduleService scheduler;

    private org.springframework.test.web.servlet.ResultActions schedule(String token, long chapter, String at) throws Exception {
        return mvc.perform(put("/api/v1/writer/chapters/" + chapter + "/schedule").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(at == null ? "{}" : json("{'publishAt':'" + at + "'}")));
    }

    private void approveChapter(long chapter) throws Exception {
        mvc.perform(post("/admin/writers/chapters/" + chapter + "/approve").with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
    }

    @Test
    void writerSchedulesChaptersAndSeesPerChapterStats() throws Exception {
        String token = writer("w_sched", "Hẹn Giờ");
        long story = draftStory(token, "Truyện hẹn giờ");
        long ch1 = chapter(token, story, 400);
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/admin/writers/stories/" + story + "/approve").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();

        long ch2 = chapter(token, story, 400);
        java.time.LocalDateTime later = java.time.LocalDateTime.now().plusHours(3).withNano(0).withSecond(0);
        schedule(token, ch2, java.time.LocalDateTime.now().plusMinutes(2).toString()).andExpect(status().isBadRequest());
        schedule(token, ch2, java.time.LocalDateTime.now().plusDays(90).toString()).andExpect(status().isBadRequest());
        schedule(token, ch2, "ngày mai").andExpect(status().isBadRequest());
        schedule(token, ch2, later.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.publishAt", startsWith(later.toString().substring(0, 16))))
                .andExpect(jsonPath("$.scheduled").value(false));
        mvc.perform(post("/api/v1/writer/chapters/" + ch2 + "/submit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(get("/admin/writers/chapters/" + ch2).with(user("editor").roles("EDITOR")))
                .andExpect(content().string(containsString("Tác giả hẹn đăng lúc")));
        approveChapter(ch2);
        Chapter waiting = entities.find(Chapter.class, ch2);
        assertFalse(waiting.getPublished());
        assertEquals(later, waiting.getScheduledAt());
        mvc.perform(get("/api/v1/chapters/" + ch2)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/writer/stories/" + story + "/chapters").header("Authorization", token))
                .andExpect(jsonPath("$[1].scheduled").value(true));
        assertTrue(entities.createQuery("select n.body from Notice n where n.kind = 'WRITER' order by n.id desc", String.class)
                .setMaxResults(1).getSingleResult().contains("sẽ tự đăng lúc"));

        // Đổi giờ khi đã duyệt thì giữ duyệt; tới giờ thì tự đăng
        java.time.LocalDateTime sooner = later.minusHours(1);
        schedule(token, ch2, sooner.toString()).andExpect(jsonPath("$.scheduled").value(true));
        assertEquals(sooner, entities.find(Chapter.class, ch2).getScheduledAt());
        entities.find(Chapter.class, ch2).setScheduledAt(java.time.LocalDateTime.now().minusMinutes(1));
        entities.flush();
        scheduler.publishDue();
        entities.flush();
        assertTrue(entities.find(Chapter.class, ch2).getPublished());
        schedule(token, ch2, later.toString()).andExpect(status().isBadRequest());

        // Sửa chương đang hẹn giờ: về nháp, bỏ lịch, giữ giờ mong muốn
        long ch3 = chapter(token, story, 400);
        schedule(token, ch3, later.toString());
        mvc.perform(post("/api/v1/writer/chapters/" + ch3 + "/submit").header("Authorization", token));
        approveChapter(ch3);
        mvc.perform(put("/api/v1/writer/chapters/" + ch3).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Sửa','content':'" + "b".repeat(400) + "'}")))
                .andExpect(jsonPath("$.review").value("DRAFT")).andExpect(jsonPath("$.scheduled").value(false));
        Chapter edited = entities.find(Chapter.class, ch3);
        assertNull(edited.getScheduledAt());
        assertEquals(later, edited.getWantedAt());
        scheduler.publishDue();
        assertFalse(entities.find(Chapter.class, ch3).getPublished());
        // Bỏ hẹn chương đã duyệt thì đăng ngay
        mvc.perform(post("/api/v1/writer/chapters/" + ch3 + "/submit").header("Authorization", token));
        approveChapter(ch3);
        schedule(token, ch3, null).andExpect(jsonPath("$.published").value(true));

        // Thống kê: 4 người đọc chương 1, 2 người đọc chương 2 (giữ 50%), 1 người đọc xong chương 2
        var today = java.time.LocalDate.now();
        for (int i = 0; i < 4; i++) entities.persist(new com.yomii_app.backend.entity.DailyRead("u" + i, today, ch1, story));
        entities.persist(new com.yomii_app.backend.entity.DailyRead("u0", today.minusDays(1), ch1, story));
        for (int i = 0; i < 2; i++) entities.persist(new com.yomii_app.backend.entity.DailyRead("u" + i, today, ch2, story));
        entities.persist(new com.yomii_app.backend.entity.ReadMark("u0", story, ch2));
        entities.flush();
        mvc.perform(get("/api/v1/writer/stories/" + story + "/stats").header("Authorization", token))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].readers").value(4)).andExpect(jsonPath("$[0].keep").value(100))
                .andExpect(jsonPath("$[1].readers").value(2)).andExpect(jsonPath("$[1].keep").value(50))
                .andExpect(jsonPath("$[1].finished").value(1)).andExpect(jsonPath("$[2].readers").value(0));
        String other = writer("w_spy", "Tò Mò");
        mvc.perform(get("/api/v1/writer/stories/" + story + "/stats").header("Authorization", other)).andExpect(status().isNotFound());
    }

    @Test
    void writerEarnsShareOfDonationsAndUnlocks() throws Exception {
        String token = writer("w_earn", "Kiếm Xu");
        long story = draftStory(token, "Truyện có xu");
        long ch1 = chapter(token, story, 400);
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/admin/writers/stories/" + story + "/approve").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        User owner = entities.createQuery("select u from User u where u.username = 'w_earn'", User.class).getSingleResult();
        long start = owner.getCoins();

        String reader = register("w_fan");
        User fan = entities.createQuery("select u from User u where u.username = 'w_fan'", User.class).getSingleResult();
        fan.setCoins(1000L);
        entities.flush();
        mvc.perform(post("/api/v1/stories/" + story + "/donations").header("Authorization", reader).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'coins':100}")))
                .andExpect(status().isOk());
        entities.flush();
        entities.refresh(owner);
        assertEquals(start + 70, owner.getCoins());

        // Chương trả phí (admin bật đọc sớm): tác giả nhận 50% giá mở khóa
        long later = 0;
        for (int i = 2; i <= com.yomii_app.backend.entity.Chapter.FREE_CHAPTERS + 1; i++) later = chapter(token, story, 400);
        Chapter paid = entities.find(Chapter.class, later);
        paid.setReview("APPROVED");
        paid.setPublished(true);
        paid.setEarlyAccess(true);
        paid.setFreeAt(java.time.LocalDateTime.now().plusDays(7));
        entities.flush();
        mvc.perform(post("/api/v1/chapters/" + later + "/unlock").header("Authorization", reader)).andExpect(status().isOk());
        entities.flush();
        entities.refresh(owner);
        assertEquals(start + 70 + 25, owner.getCoins());

        // Tác giả tự ủng hộ truyện mình thì không nhận lại
        owner.setCoins(owner.getCoins() + 100);
        entities.flush();
        long before = owner.getCoins();
        mvc.perform(post("/api/v1/stories/" + story + "/donations").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'coins':50}"))).andExpect(status().isOk());
        entities.flush();
        entities.refresh(owner);
        assertEquals(before - 50, owner.getCoins());

        mvc.perform(get("/api/v1/writer/earnings").header("Authorization", token))
                .andExpect(jsonPath("$.total").value(95)).andExpect(jsonPath("$.last30Days").value(95))
                .andExpect(jsonPath("$.donatePercent").value(70)).andExpect(jsonPath("$.recent", hasSize(2)))
                .andExpect(jsonPath("$.recent[0].label", startsWith("Mở chương")));

        // Admin đổi tỉ lệ
        mvc.perform(post("/admin/coin-settings/writer").param("writerShareDonate", "101").param("writerShareUnlock", "50")
                .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(flash().attributeExists("formError"));
        mvc.perform(post("/admin/coin-settings/writer").param("writerShareDonate", "0").param("writerShareUnlock", "50")
                .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/api/v1/stories/" + story + "/donations").header("Authorization", reader).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'coins':100}"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/writer/earnings").header("Authorization", token)).andExpect(jsonPath("$.total").value(95));
        mvc.perform(post("/admin/coin-settings/writer").param("writerShareDonate", "70").param("writerShareUnlock", "50")
                .with(user("admin").roles("ADMIN")).with(csrf()));
    }

    private org.springframework.mock.web.MockMultipartFile page(String name) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4, 6, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new org.springframework.mock.web.MockMultipartFile("images", name, "image/png", bytes.toByteArray());
    }

    @Test
    void writerPublishesComicWithImagePages() throws Exception {
        String token = writer("w_comic", "Họa Sĩ");
        String body = mvc.perform(post("/api/v1/writer/stories").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'title':'Truyện tranh thử','description':'Có tranh','categoryIds':[" + category + "],'type':'COMIC'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("COMIC"))
                .andReturn().getResponse().getContentAsString();
        long story = id(body);
        long ch = id(mvc.perform(post("/api/v1/writer/stories/" + story + "/chapters").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'title':'Mở màn'}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        // Chưa có trang thì chưa gửi duyệt được
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("trang ảnh")));
        mvc.perform(post("/api/v1/writer/chapters/" + ch + "/check").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

        String uploaded = mvc.perform(multipart("/api/v1/writer/chapters/" + ch + "/pages").file(page("1.png")).file(page("2.png"))
                        .file(page("3.png")).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pages", hasSize(3)))
                .andExpect(jsonPath("$.pages[0].number").value(1))
                .andExpect(jsonPath("$.pages[0].image", startsWith("http")))
                .andReturn().getResponse().getContentAsString();
        var pageIds = new java.util.ArrayList<Long>();
        var m = Pattern.compile("\\{\"id\":(\\d+),\"number\"").matcher(uploaded);
        while (m.find()) pageIds.add(Long.parseLong(m.group(1)));
        assertEquals(3, pageIds.size());
        // Đổi thứ tự, xóa một trang
        mvc.perform(post("/api/v1/writer/pages/" + pageIds.get(2) + "/move").param("direction", "up").header("Authorization", token))
                .andExpect(jsonPath("$.pages[1].id").value(pageIds.get(2)));
        mvc.perform(delete("/api/v1/writer/pages/" + pageIds.get(0)).header("Authorization", token))
                .andExpect(jsonPath("$.pages", hasSize(2))).andExpect(jsonPath("$.pages[0].number").value(1));
        // Người khác không sửa được trang
        String other = writer("w_comic_spy", "Kẻ Lạ");
        mvc.perform(delete("/api/v1/writer/pages/" + pageIds.get(1)).header("Authorization", other)).andExpect(status().isNotFound());
        // File không phải ảnh bị từ chối
        mvc.perform(multipart("/api/v1/writer/chapters/" + ch + "/pages")
                        .file(new org.springframework.mock.web.MockMultipartFile("images", "x.png", "image/png", "khong phai anh".getBytes()))
                        .header("Authorization", token))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/writer/stories/" + story + "/chapters").header("Authorization", token))
                .andExpect(jsonPath("$[0].pages").value(2));
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pendingChapters").value(1));
        mvc.perform(get("/admin/writers/chapters/" + ch).with(user("editor").roles("EDITOR")))
                .andExpect(content().string(containsString("Truyện tranh · 2 trang")))
                .andExpect(content().string(not(containsString("AI kiểm tra chương"))));
        mvc.perform(post("/admin/writers/stories/" + story + "/approve").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        mvc.perform(get("/api/v1/chapters/" + ch)).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("COMIC")).andExpect(jsonPath("$.pages", hasSize(2)));

        // Thêm trang vào chương đã đăng: chương ẩn, chờ duyệt lại
        mvc.perform(multipart("/api/v1/writer/chapters/" + ch + "/pages").file(page("4.png")).header("Authorization", token))
                .andExpect(jsonPath("$.review").value("DRAFT")).andExpect(jsonPath("$.published").value(false));
    }

    @Test
    void adminSeesCopiedChaptersAndAiCoverCheck() throws Exception {
        String text = String.join("\n", java.util.stream.IntStream.range(0, 10).mapToObj(i ->
                "Câu chuyện thứ " + i + " kể về một cô bé sống bên bờ sông, mỗi sáng đều ra bến đợi chuyến đò sớm nhất.").toList());
        // Truyện gốc của người khác
        String origin = writer("w_origin", "Người Gốc");
        long first = id(mvc.perform(post("/api/v1/writer/stories").header("Authorization", origin).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'title':'Bến đò','description':'Gốc','categoryIds':[" + category + "]}"))).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/v1/writer/stories/" + first + "/chapters").header("Authorization", origin).contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(java.util.Map.of("title", "Một", "content", text))));
        // Truyện chép
        String copier = writer("w_copier", "Người Chép");
        long second = id(mvc.perform(post("/api/v1/writer/stories").header("Authorization", copier).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'title':'Đò sớm','description':'Chép','categoryIds':[" + category + "]}"))).andReturn().getResponse().getContentAsString());
        long copied = id(mvc.perform(post("/api/v1/writer/stories/" + second + "/chapters").header("Authorization", copier).contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(java.util.Map.of("title", "Một", "content", "Mở đầu.\n" + text))))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(get("/admin/writers/chapters/" + copied).with(user("editor").roles("EDITOR")))
                .andExpect(content().string(containsString("Có thể chép từ truyện khác")))
                .andExpect(content().string(containsString("Bến đò · Chương 1")));
        // Chương viết riêng thì không bị cảnh báo
        long own = id(mvc.perform(post("/api/v1/writer/stories/" + second + "/chapters").header("Authorization", copier).contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(java.util.Map.of("title", "Hai",
                        "content", String.join("\n", java.util.stream.IntStream.range(0, 6).mapToObj(i ->
                                "Đoạn riêng số " + i + " nói về chuyến đi xa của cậu bé cùng người ông già trên chiếc xe đạp cũ.").toList())))))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(get("/admin/writers/chapters/" + own).with(user("editor").roles("EDITOR")))
                .andExpect(content().string(not(containsString("Có thể chép từ truyện khác"))))
                .andExpect(content().string(containsString("Không thấy câu trùng")));

        // AI xem ảnh bìa
        when(gemini.enabled()).thenReturn(true);
        when(gemini.generateJsonWithImage(anyString(), anyString(), any(byte[].class), eq("image/png")))
                .thenReturn(java.util.Map.of("verdict", "review", "summary", "Bìa có logo lạ.", "issues", java.util.List.of("Có logo thương hiệu khác")));
        mvc.perform(post("/admin/ai/content/cover/" + second).with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("chưa có ảnh bìa")));
        mvc.perform(multipart("/api/v1/writer/stories/" + second + "/cover")
                        .file(new org.springframework.mock.web.MockMultipartFile("image", "c.png", "image/png", page("c.png").getBytes()))
                        .header("Authorization", copier))
                .andExpect(status().isOk());
        mvc.perform(post("/admin/ai/content/cover/" + second).with(user("editor").roles("EDITOR")).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value("review"))
                .andExpect(jsonPath("$.issues[0]").value("Có logo thương hiệu khác"));
        mvc.perform(get("/admin/writers/stories/" + second).with(user("editor").roles("EDITOR")))
                .andExpect(content().string(containsString("AI xem ảnh bìa")));
    }

    private long approvedStory(String token, String title) throws Exception {
        long story = draftStory(token, title);
        chapter(token, story, 400);
        mvc.perform(post("/api/v1/writer/stories/" + story + "/submit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/admin/writers/stories/" + story + "/approve").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        return story;
    }

    @Test
    void writingContestFromEntryToPrize() throws Exception {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
        mvc.perform(post("/admin/contests").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", "Truyện ngắn mùa hè").param("theme", "Mùa hè").param("description", "Viết về mùa hè")
                        .param("startAt", now.minusHours(1).format(f)).param("endAt", now.plusDays(3).format(f))
                        .param("prize1", "500").param("prize2", "200").param("prize3", "0").param("newStoriesOnly", "true"))
                .andExpect(status().is3xxRedirection());
        // Biên tập viên không vào được trang cuộc thi (chỉ quản trị viên)
        mvc.perform(get("/admin/contests").with(user("editor").roles("EDITOR"))).andExpect(status().isForbidden());
        entities.flush();
        com.yomii_app.backend.entity.Contest contest = entities.createQuery("select c from Contest c where c.title = 'Truyện ngắn mùa hè'",
                com.yomii_app.backend.entity.Contest.class).getSingleResult();
        long id = contest.getId();
        mvc.perform(get("/api/v1/contests")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].phase").value("OPEN")).andExpect(jsonPath("$[0].prize1").value(500));

        String a = writer("w_ct_a", "Tác Giả A");
        String b = writer("w_ct_b", "Tác Giả B");
        long storyA = approvedStory(a, "Hè rực rỡ");
        long storyB = approvedStory(b, "Hè yên tĩnh");
        long draft = draftStory(a, "Chưa duyệt");
        // Truyện chưa duyệt không dự thi được
        mvc.perform(get("/api/v1/writer/contests/" + id + "/stories").header("Authorization", a))
                .andExpect(jsonPath("$[?(@.storyId == " + draft + ")].problem", hasItem(containsString("duyệt"))));
        mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + draft + "}")).andExpect(status().isBadRequest());
        // Truyện tạo trước khi cuộc thi mở không dự thi được
        com.yomii_app.backend.entity.Story old = entities.find(com.yomii_app.backend.entity.Story.class, storyB);
        java.time.LocalDateTime created = old.getCreateAt();
        entities.createQuery("update Story s set s.createAt = :t where s.id = :id").setParameter("t", now.minusDays(5)).setParameter("id", storyB).executeUpdate();
        entities.clear();
        mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + storyB + "}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("truyện mới")));
        entities.createQuery("update Story s set s.createAt = :t where s.id = :id").setParameter("t", created).setParameter("id", storyB).executeUpdate();
        entities.clear();
        // Người khác không gửi truyện của A được
        mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + storyA + "}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + storyA + "}")).andExpect(status().isOk()).andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].mine").value(true));
        mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + storyA + "}")).andExpect(status().isBadRequest());
        String entryB = mvc.perform(post("/api/v1/writer/contests/" + id + "/entries").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"storyId\":" + storyB + "}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long entryAId = ((Number) com.jayway.jsonpath.JsonPath.<java.util.List<Object>>read(entryB, "$.entries[?(@.storyId == " + storyA + ")].id").get(0)).longValue();
        long entryBId = ((Number) com.jayway.jsonpath.JsonPath.<java.util.List<Object>>read(entryB, "$.entries[?(@.storyId == " + storyB + ")].id").get(0)).longValue();

        // Bình chọn: tự bầu cho mình bị chặn, đổi phiếu được, mỗi người 1 phiếu
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryAId + "}")).andExpect(status().isBadRequest());
        String r1 = register("ct_reader1");
        String r2 = register("ct_reader2");
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", r1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryBId + "}")).andExpect(jsonPath("$.myVote").value(entryBId));
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", r1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryAId + "}")).andExpect(jsonPath("$.myVote").value(entryAId));
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", r2).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryAId + "}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryAId + "}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/contests/" + id)).andExpect(jsonPath("$.entries[0].storyId").value(storyA))
                .andExpect(jsonPath("$.entries[0].votes").value(3)).andExpect(jsonPath("$.entries[1].votes").value(0))
                .andExpect(jsonPath("$.canVote").value(true));

        // Chưa hết hạn nhận bài thì chưa công bố được
        mvc.perform(post("/admin/contests/" + id + "/announce").with(user("admin").roles("ADMIN")).with(csrf())
                .param("first", String.valueOf(entryAId))).andExpect(flash().attribute("formError", containsString("đang nhận bài")));
        entities.createQuery("update Contest c set c.endAt = :e, c.voteEndAt = :e where c.id = :id")
                .setParameter("e", now.minusMinutes(1)).setParameter("id", id).executeUpdate();
        entities.clear();
        mvc.perform(put("/api/v1/contests/" + id + "/vote").header("Authorization", r2).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entryId\":" + entryBId + "}")).andExpect(status().isBadRequest());
        mvc.perform(get("/admin/contests").param("view", String.valueOf(id)).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Hè rực rỡ"))).andExpect(content().string(containsString("Công bố kết quả")));
        User ownerA = entities.createQuery("select u from User u where u.username = 'w_ct_a'", User.class).getSingleResult();
        long before = ownerA.getCoins();
        mvc.perform(post("/admin/contests/" + id + "/announce").with(user("admin").roles("ADMIN")).with(csrf())
                .param("first", String.valueOf(entryAId)).param("second", String.valueOf(entryAId)))
                .andExpect(flash().attribute("formError", containsString("một giải")));
        mvc.perform(post("/admin/contests/" + id + "/announce").with(user("admin").roles("ADMIN")).with(csrf())
                .param("first", String.valueOf(entryAId)).param("second", String.valueOf(entryBId)).param("third", ""))
                .andExpect(flash().attribute("successMessage", containsString("Đã công bố")));
        entities.flush();
        entities.clear();
        assertEquals(before + 500, entities.find(User.class, ownerA.getId()).getCoins());
        mvc.perform(get("/api/v1/contests/" + id)).andExpect(jsonPath("$.contest.phase").value("ANNOUNCED"))
                .andExpect(jsonPath("$.entries[0].place").value(1)).andExpect(jsonPath("$.entries[1].place").value(2));
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", a))
                .andExpect(content().string(containsString("CONTEST")));
        // Công bố lần hai bị chặn
        mvc.perform(post("/admin/contests/" + id + "/announce").with(user("admin").roles("ADMIN")).with(csrf())
                .param("first", String.valueOf(entryBId))).andExpect(flash().attribute("formError", containsString("rồi")));
    }
}
