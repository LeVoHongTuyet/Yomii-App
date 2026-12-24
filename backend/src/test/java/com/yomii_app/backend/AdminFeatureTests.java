package com.yomii_app.backend;

import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.ChapterScheduleService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GA1 thống kê, GA2 báo cáo, GA3 khóa, GA4 bình luận ẩn, GA5 hẹn giờ, GA6 nhật ký, GA7 phân quyền,
// GA8 banner, GA9 gửi thông báo, GA10 xuất dữ liệu
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:adminfeatures;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class AdminFeatureTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired CommentRepository comments;
    @Autowired ReportRepository reports;
    @Autowired UserRepository users;
    @Autowired AuditLogRepository audit;
    @Autowired BannerRepository banners;
    @Autowired AnnouncementRepository announcements;
    @Autowired ChapterScheduleService schedule;
    @Autowired EntityManager entities;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static String json(String text) {
        return text.replace('\'', '"');
    }

    private String register(String name) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','email':'" + name + "@example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated());
        return login(name, 200);
    }

    private String login(String name, int expected) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','password':'example-pass-1'}")))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        return match.find() ? "Bearer " + match.group(1) : body;
    }

    private User account(String name) {
        return users.findByUsernameIgnoreCaseAndDeletedAtIsNull(name).orElseThrow();
    }

    private Story story(String title, boolean published) {
        var story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(published);
        story.setDescription("Giới thiệu của " + title);
        return stories.save(story);
    }

    private Chapter chapter(Story story, long number, boolean published) {
        var chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung");
        chapter.setPublished(published);
        if (published) chapter.setPublishedAt(LocalDateTime.now());
        return chapters.saveAndFlush(chapter);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return user("boss").roles("ADMIN");
    }

    // ---------- GA7 ----------
    @Test void rolesLimitWhichAdminPagesEachStaffMemberOpens() throws Exception {
        register("plain_reader");
        var editor = user("ed").roles("EDITOR");
        var moderator = user("mod").roles("MODERATOR");
        mvc.perform(get("/admin/stories").with(editor)).andExpect(status().isOk());
        mvc.perform(get("/admin/comments").with(editor)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(editor)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/comments").with(moderator)).andExpect(status().isOk());
        mvc.perform(get("/admin/reports").with(moderator)).andExpect(status().isOk());
        mvc.perform(get("/admin/stories").with(moderator)).andExpect(status().isForbidden())
                .andExpect(forwardedUrl("/admin/denied"));
        mvc.perform(get("/admin/denied").with(moderator)).andExpect(status().isForbidden())
                .andExpect(content().string(containsString("không có quyền")));
        mvc.perform(get("/admin/stats").with(moderator)).andExpect(status().isOk());
        mvc.perform(get("/admin/audit").with(moderator)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/stories").with(user("reader").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(admin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Biên tập viên")));
    }

    @Test void adminChangesRolesButCannotDropTheirOwnAdminRole() throws Exception {
        register("future_editor");
        User target = account("future_editor");
        mvc.perform(post("/admin/users/" + target.getId() + "/role").with(admin()).with(csrf()).param("role", "EDITOR"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        entities.flush();
        entities.clear();
        assertEquals("EDITOR", account("future_editor").getRole());
        mvc.perform(post("/admin/users/" + target.getId() + "/role").with(admin()).with(csrf()).param("role", "KING"))
                .andExpect(flash().attributeExists("formError"));
        mvc.perform(post("/admin/users/" + target.getId() + "/role").with(user("future_editor").roles("ADMIN"))
                        .with(csrf()).param("role", "USER"))
                .andExpect(flash().attributeExists("formError"));
    }

    // ---------- GA3 ----------
    @Test void lockedAccountCannotLogInOrUseItsTokenUntilUnlocked() throws Exception {
        String token = register("rule_breaker");
        Story book = story("Truyện bị spam", true);
        User target = account("rule_breaker");
        mvc.perform(post("/admin/users/" + target.getId() + "/lock").with(admin()).with(csrf())
                        .param("duration", "3"))
                .andExpect(flash().attribute("formError", containsString("lý do")));
        mvc.perform(post("/admin/users/" + target.getId() + "/lock").with(admin()).with(csrf())
                        .param("duration", "3").param("reason", "Spam bình luận"))
                .andExpect(flash().attributeExists("successMessage"));
        entities.flush();
        entities.clear();
        assertTrue(account("rule_breaker").isLocked());

        assertTrue(login("rule_breaker", 403).contains("Spam bình luận"));
        mvc.perform(post("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'lại spam'}")))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/admin/users/" + target.getId() + "/lock").with(admin()).with(csrf())
                        .param("duration", "forever").param("reason", "Tái phạm"))
                .andExpect(flash().attributeExists("successMessage"));
        entities.flush();
        entities.clear();
        assertTrue(account("rule_breaker").isLockedForever());
        assertTrue(login("rule_breaker", 403).contains("vĩnh viễn"));

        mvc.perform(post("/admin/users/" + target.getId() + "/unlock").with(admin()).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        entities.flush();
        entities.clear();
        assertFalse(account("rule_breaker").isLocked());
        assertTrue(login("rule_breaker", 200).startsWith("Bearer "));
    }

    // ---------- GA2 + GA4 + GA6 ----------
    @Test void reportResolutionHidesCommentButItsAuthorStillSeesIt() throws Exception {
        String author = register("loud_reader");
        String other = register("quiet_reader");
        Story book = story("Truyện có tranh cãi", true);
        String body = mvc.perform(post("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", author)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'Bình luận gây tranh cãi'}")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"id\":(\\d+)").matcher(body);
        assertTrue(match.find());
        Comment comment = comments.findById(Long.valueOf(match.group(1))).orElseThrow();

        Report report = new Report();
        report.setReporter(account("quiet_reader"));
        report.setStory(book);
        report.setComment(comment);
        report.setReason("OFFENSIVE");
        reports.saveAndFlush(report);

        mvc.perform(post("/admin/reports/" + report.getId() + "/resolve").with(user("mod").roles("MODERATOR")).with(csrf())
                        .param("hideComment", "true").param("resolution", "Ngôn từ xúc phạm"))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        entities.clear();
        Report handled = reports.findById(report.getId()).orElseThrow();
        assertEquals("mod", handled.getHandledBy());
        assertEquals("Ngôn từ xúc phạm", handled.getResolution());
        assertFalse(comments.findById(comment.getId()).orElseThrow().getStatus());

        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", other))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments"))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", author))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].hidden").value(true));
        mvc.perform(get("/api/v1/profile/activity").header("Authorization", author))
                .andExpect(jsonPath("$.comments[0].hidden").value(true));

        var log = audit.findTop500ByOrderByCreateAtDescIdDesc();
        assertFalse(log.isEmpty());
        assertEquals("mod", log.getFirst().getActor());
        assertEquals("Ẩn bình luận và xử lý", log.getFirst().getAction());
        assertEquals("Báo cáo", log.getFirst().getTargetType());
        assertTrue(log.getFirst().getTargetLabel().contains("Truyện có tranh cãi"));
    }

    // ---------- GA6 ----------
    @Test void auditLogsSuccessfulChangesOnlyAndShowsThem() throws Exception {
        register("someone");
        User target = account("someone");
        mvc.perform(post("/admin/users/" + target.getId() + "/role").with(admin()).with(csrf()).param("role", "MODERATOR"));
        mvc.perform(post("/admin/users/" + target.getId() + "/lock").with(admin()).with(csrf()).param("duration", "7"));
        var log = audit.findTop500ByOrderByCreateAtDescIdDesc();
        assertEquals(1, log.size(), "khóa thiếu lý do bị từ chối nên không ghi");
        assertEquals("Đổi vai trò", log.getFirst().getAction());
        assertEquals("someone → MODERATOR", log.getFirst().getTargetLabel());
        assertEquals("boss", log.getFirst().getActor());
        mvc.perform(get("/admin/audit").with(admin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("someone → MODERATOR")));
    }

    // ---------- GA5 ----------
    @Test void scheduledChapterStaysHiddenUntilItsTimeThenPublishes() throws Exception {
        Story book = story("Truyện hẹn giờ", true);
        chapter(book, 1, true);
        Chapter later = chapter(book, 2, false);
        later.setScheduledAt(LocalDateTime.now().plusHours(1));
        Chapter due = chapter(book, 3, false);
        due.setScheduledAt(LocalDateTime.now().minusMinutes(1));
        chapters.saveAndFlush(later);
        chapters.saveAndFlush(due);

        assertEquals(1, schedule.publishDue());
        entities.flush();
        entities.clear();
        Chapter published = chapters.findById(due.getId()).orElseThrow();
        assertTrue(published.getPublished());
        assertNull(published.getScheduledAt());
        assertNotNull(published.getPublishedAt());
        Chapter waiting = chapters.findById(later.getId()).orElseThrow();
        assertFalse(waiting.getPublished());
        assertNotNull(waiting.getScheduledAt());
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/chapters"))
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/admin/chapters").param("storyId", String.valueOf(book.getId())).with(admin()))
                .andExpect(status().isOk());
    }

    // ---------- GA8 ----------
    @Test void bannersListOnlyActiveOnesOfVisibleStoriesInOrder() throws Exception {
        Story first = story("Banner thứ nhất", true);
        Story second = story("Banner thứ hai", true);
        Story draft = story("Banner bản nháp", false);
        mvc.perform(post("/admin/banners").with(user("ed").roles("EDITOR")).with(csrf())
                .param("storyId", String.valueOf(second.getId())).param("sortOrder", "2").param("active", "true"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/admin/banners").with(admin()).with(csrf())
                .param("storyId", String.valueOf(first.getId())).param("sortOrder", "1").param("active", "true"));
        mvc.perform(post("/admin/banners").with(admin()).with(csrf())
                .param("storyId", String.valueOf(draft.getId())).param("sortOrder", "0").param("active", "true"));
        mvc.perform(post("/admin/banners").with(admin()).with(csrf()).param("sortOrder", "3"))
                .andExpect(flash().attribute("formError", containsString("chọn truyện")));
        mvc.perform(post("/admin/banners").with(user("mod").roles("MODERATOR")).with(csrf())
                .param("storyId", String.valueOf(first.getId()))).andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/banners"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].story.title").value("Banner thứ nhất"))
                .andExpect(jsonPath("$[1].story.title").value("Banner thứ hai"));

        Banner off = banners.listForAdmin().stream().filter(b -> b.getStory().getId().equals(first.getId())).findFirst().orElseThrow();
        mvc.perform(post("/admin/banners/" + off.getId() + "/update").with(admin()).with(csrf()).param("sortOrder", "1"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/api/v1/banners")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/admin/banners").with(admin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Banner bản nháp")));
    }

    // ---------- GA9 ----------
    @Test void announcementsReachEveryoneOrOnlyAStorysFollowers() throws Exception {
        String fan = register("big_fan");
        String casual = register("casual");
        Story book = story("Truyện được theo dõi", true);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/profile/favorites/" + book.getId()).param("enabled", "true").header("Authorization", fan)).andExpect(status().is2xxSuccessful());

        mvc.perform(post("/admin/announcements").with(admin()).with(csrf())
                        .param("audience", "story").param("storyId", String.valueOf(book.getId()))
                        .param("title", "Truyện nghỉ một tuần").param("body", "Tác giả nghỉ Tết."))
                .andExpect(flash().attribute("successMessage", containsString("1 người")));
        mvc.perform(post("/admin/announcements").with(admin()).with(csrf())
                        .param("audience", "all").param("title", "Bảo trì tối nay").param("body", "Từ 23h đến 23h30."))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/admin/announcements").with(admin()).with(csrf())
                        .param("audience", "all").param("title", " ").param("body", "x"))
                .andExpect(flash().attribute("formError", containsString("tiêu đề")));

        assertEquals(2, kindCount("big_fan"));
        assertEquals(1, kindCount("casual"));
        assertEquals(2, announcements.findTop50ByOrderByCreateAtDescIdDesc().size());
        mvc.perform(get("/admin/announcements").with(admin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bảo trì tối nay")));
    }

    private long kindCount(String username) {
        return entities.createQuery("select count(n) from Notice n where n.user.username = :u and n.kind = :k", Long.class)
                .setParameter("u", username).setParameter("k", Notice.ANNOUNCE).getSingleResult();
    }

    // ---------- GA10 ----------
    @Test void exportsOpenInExcelWithVietnameseAndNoFormulas() throws Exception {
        story("=HYPERLINK(\"x\")", true);
        story("Truyện, có dấu phẩy", true);
        register("excel_user");
        var storiesCsv = mvc.perform(get("/admin/export/stories.csv").with(user("ed").roles("EDITOR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("yomii-truyen-")))
                .andReturn().getResponse().getContentAsByteArray();
        String text = new String(storiesCsv, StandardCharsets.UTF_8);
        assertTrue(text.startsWith("\uFEFFID,Tên truyện"));
        assertTrue(text.contains("\"'=HYPERLINK(\"\"x\"\")\""));
        assertTrue(text.contains("\"Truyện, có dấu phẩy\""));

        mvc.perform(get("/admin/export/users.csv").with(user("ed").roles("EDITOR"))).andExpect(status().isForbidden());
        String usersCsv = new String(mvc.perform(get("/admin/export/users.csv").with(admin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(usersCsv.contains("excel_user,excel_user@example.com"));
        assertTrue(usersCsv.contains("Người đọc"));
    }

    // ---------- GA1 ----------
    @Test void statsCountNewThingsPerPeriod() throws Exception {
        register("new_today");
        Story book = story("Truyện mới hôm nay", true);
        chapter(book, 1, true);
        for (String period : new String[]{"day", "week", "month", "nonsense"}) {
            mvc.perform(get("/admin/stats").param("period", period).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Người dùng mới")))
                    .andExpect(content().string(containsString("Chương mới đăng")));
        }
        var model = mvc.perform(get("/admin/stats").with(admin())).andReturn().getModelAndView().getModel();
        @SuppressWarnings("unchecked")
        var series = (java.util.List<com.yomii_app.backend.controller.StatsController.Series>) model.get("series");
        assertEquals(14, series.getFirst().bars().size());
        assertTrue(series.stream().filter(s -> s.key().equals("users")).findFirst().orElseThrow().total() >= 1);
        assertEquals(1, series.stream().filter(s -> s.key().equals("chapters")).findFirst().orElseThrow().total());
    }
}
