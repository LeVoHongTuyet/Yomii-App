package com.yomii_app.backend;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Report;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.NoticeRepository;
import com.yomii_app.backend.repository.ReportRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.UserService;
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

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GM1 xóa tài khoản, GM2 đánh giá, GM3 xếp hạng, GM4 báo cáo, GM8 trang chia sẻ, GM11 hộp thư
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:community;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class CommunityTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired CommentRepository comments;
    @Autowired ReportRepository reports;
    @Autowired NoticeRepository notices;
    @Autowired UserRepository users;
    @Autowired UserService userService;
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
        return login(name);
    }

    private String login(String name) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','password':'example-pass-1'}")))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        return match.find() ? "Bearer " + match.group(1) : null;
    }

    private Story story(String title, boolean published) {
        var story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(published);
        story.setDescription("Giới thiệu của " + title);
        return stories.save(story);
    }

    private Chapter chapter(Story story) {
        var chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Mở đầu");
        chapter.setChapterNumber(1L);
        chapter.setContent("Nội dung");
        chapter.setPublished(true);
        return chapters.saveAndFlush(chapter);
    }

    private Long comment(String auth, Story story, String text) throws Exception {
        String body = mvc.perform(post("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'" + text + "'}")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"id\":(\\d+)").matcher(body);
        match.find();
        return Long.valueOf(match.group(1));
    }

    private void rate(String auth, Story story, int score, int expected) throws Exception {
        mvc.perform(put("/api/v1/stories/" + story.getId() + "/rating").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":" + score + "}"))
                .andExpect(status().is(expected));
    }

    @Test void ratingsAverageAndRememberEachReadersScore() throws Exception {
        Story book = story("Truyện chấm điểm", true);
        String a = register("rater_a");
        String b = register("rater_b");
        rate(a, book, 5, 200);
        rate(a, book, 4, 200);
        rate(b, book, 2, 200);
        rate(b, book, 6, 400);
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/rating").header("Authorization", a))
                .andExpect(jsonPath("$.average").value(3.0))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.mine").value(4));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/rating"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mine").value(nullValue()));
        mvc.perform(delete("/api/v1/stories/" + book.getId() + "/rating").header("Authorization", b))
                .andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.mine").value(nullValue()));
        mvc.perform(put("/api/v1/stories/" + book.getId() + "/rating")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":3}"))
                .andExpect(status().isUnauthorized());
        rate(a, story("Truyện ẩn", false), 5, 404);
    }

    @Test void rankingsOrderByViewsFavoritesAndRatingWithinThePeriod() throws Exception {
        Story popular = story("Xem nhiều", true);
        Story liked = story("Được thích", true);
        story("Chưa đăng", false);
        Chapter first = chapter(popular);
        Chapter second = chapter(liked);
        String a = register("ranker_a");
        String b = register("ranker_b");
        mvc.perform(post("/api/v1/chapters/" + first.getId() + "/view").header("Authorization", a)).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/chapters/" + first.getId() + "/view").header("Authorization", b)).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/chapters/" + second.getId() + "/view").header("Authorization", a)).andExpect(status().isNoContent());
        for (String auth : new String[]{a, b}) {
            mvc.perform(put("/api/v1/profile/favorites/" + liked.getId()).param("enabled", "true").header("Authorization", auth))
                    .andExpect(status().isOk());
        }
        rate(a, popular, 3, 200);
        rate(a, liked, 5, 200);

        mvc.perform(get("/api/v1/rankings").param("metric", "views").param("period", "day"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].story.title").value("Xem nhiều"))
                .andExpect(jsonPath("$[0].value").value(2.0))
                .andExpect(jsonPath("$[0].rank").value(1))
                .andExpect(jsonPath("$[1].story.title").value("Được thích"));
        mvc.perform(get("/api/v1/rankings").param("metric", "favorites").param("period", "week"))
                .andExpect(jsonPath("$[0].story.title").value("Được thích"))
                .andExpect(jsonPath("$[0].count").value(2))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/rankings").param("metric", "rating").param("period", "month"))
                .andExpect(jsonPath("$[0].story.title").value("Được thích"))
                .andExpect(jsonPath("$[0].value").value(5.0));
        mvc.perform(get("/api/v1/rankings").param("metric", "views").param("period", "all"))
                .andExpect(jsonPath("$[0].story.title").value("Xem nhiều"));
        mvc.perform(get("/api/v1/rankings").param("metric", "likes")).andExpect(status().isBadRequest());
    }

    @Test void reportedCommentCanBeHiddenAndBothSidesAreNotified() throws Exception {
        Story book = story("Truyện có báo cáo", true);
        String writer = register("writer");
        String reader = register("reporter");
        Long commentId = comment(writer, book, "Nội dung xấu");
        String report = "{'type':'COMMENT','targetId':" + commentId + ",'reason':'OFFENSIVE','note':'Chửi bậy'}";
        mvc.perform(post("/api/v1/reports").header("Authorization", reader)
                .contentType(MediaType.APPLICATION_JSON).content(json(report))).andExpect(status().isCreated());
        // Gửi lại khi chưa xử lý thì không tạo thêm
        mvc.perform(post("/api/v1/reports").header("Authorization", reader)
                .contentType(MediaType.APPLICATION_JSON).content(json(report))).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/reports").header("Authorization", writer)
                .contentType(MediaType.APPLICATION_JSON).content(json(report))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/reports").header("Authorization", reader).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'type':'COMMENT','targetId':" + commentId + ",'reason':'BORED'}"))).andExpect(status().isBadRequest());
        assertEquals(1, reports.countByStatus(Report.PENDING));

        mvc.perform(get("/admin/reports").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Nội dung xấu")))
                .andExpect(content().string(containsString("Xúc phạm, thô tục")));
        Report saved = reports.listForAdmin().getFirst();
        mvc.perform(post("/admin/reports/" + saved.getId() + "/resolve").param("hideComment", "true")
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        entities.clear();
        assertFalse(comments.findById(commentId).orElseThrow().getStatus());
        assertEquals(Report.RESOLVED, reports.findById(saved.getId()).orElseThrow().getStatus());

        mvc.perform(get("/api/v1/profile/notices").header("Authorization", writer))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].kind").value(Notice.COMMENT_HIDDEN));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", reader))
                .andExpect(jsonPath("$.items[0].kind").value(Notice.REPORT))
                .andExpect(jsonPath("$.items[0].storyId").value(book.getId()));
        mvc.perform(put("/api/v1/profile/notices/read").header("Authorization", reader)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/profile/notices/unread").header("Authorization", reader)).andExpect(content().string("0"));
        mvc.perform(get("/api/v1/profile/notices")).andExpect(status().isUnauthorized());
    }

    @Test void storyReportCanBeDismissed() throws Exception {
        Story book = story("Truyện bị báo cáo", true);
        String reader = register("story_reporter");
        mvc.perform(post("/api/v1/reports").header("Authorization", reader).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'type':'STORY','targetId':" + book.getId() + ",'reason':'COPYRIGHT'}"))).andExpect(status().isCreated());
        Report saved = reports.listForAdmin().getFirst();
        mvc.perform(post("/admin/reports/" + saved.getId() + "/dismiss").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertEquals(Report.DISMISSED, reports.findById(saved.getId()).orElseThrow().getStatus());
        mvc.perform(post("/admin/reports/999999/dismiss").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test void readerCanDeleteOwnAccountWithPasswordAndAdminCanPurgeIt() throws Exception {
        Story book = story("Truyện của người rời đi", true);
        String auth = register("leaver");
        String other = register("stayer");
        comment(auth, book, "Tạm biệt");
        rate(auth, book, 4, 200);
        Long otherComment = comment(other, book, "Ở lại");
        mvc.perform(post("/api/v1/reports").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'type':'COMMENT','targetId':" + otherComment + ",'reason':'SPAM'}"))).andExpect(status().isCreated());

        mvc.perform(delete("/api/v1/profile").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'password':'wrong-pass'}"))).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/profile").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'password':'example-pass-1'}"))).andExpect(status().isNoContent());
        assertEquals(null, login("leaver"));
        mvc.perform(get("/api/v1/profile/activity").header("Authorization", auth)).andExpect(status().isUnauthorized());

        String id = entities.createQuery("select u.id from User u where u.username = :n", String.class).setParameter("n", "leaver").getSingleResult();
        assertNotNull(users.findById(id).orElseThrow().getDeletedAt());
        // Admin xóa vĩnh viễn: dữ liệu mới (đánh giá, báo cáo, hộp thư) không chặn việc xóa
        entities.flush();
        entities.clear();
        entities.createQuery("delete from Comment c where c.user.id = :id").setParameter("id", id).executeUpdate();
        userService.deleteForceUser(id);
        entities.flush();
        assertTrue(users.findById(id).isEmpty());
    }

    @Test void sharePageShowsPublishedStoryAndOpensTheApp() throws Exception {
        Story book = story("Truyện chia sẻ", true);
        Story hidden = story("Truyện ẩn", false);
        mvc.perform(get("/s/" + book.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Truyện chia sẻ")))
                .andExpect(content().string(containsString("yomii://story/" + book.getId())))
                .andExpect(content().string(containsString("og:title")));
        mvc.perform(get("/s/" + hidden.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/s/abc")).andExpect(status().isNotFound());
    }

    @Test void newChapterLandsInFollowersInbox() throws Exception {
        Story book = story("Truyện theo dõi", true);
        String reader = register("inbox_reader");
        mvc.perform(put("/api/v1/profile/favorites/" + book.getId()).param("enabled", "true").header("Authorization", reader))
                .andExpect(status().isOk());
        chapter(book);
        context.getBean(com.yomii_app.backend.push.NewChapterService.class).notifyPending();
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", reader))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].kind").value(Notice.CHAPTER))
                .andExpect(jsonPath("$.items[0].title").value("Truyện theo dõi"));
        assertEquals(1, notices.count());
    }

    @Test void commentHiddenByAdminEditNotifiesWriter() throws Exception {
        Story book = story("Truyện sửa bình luận", true);
        String writer = register("edited_writer");
        Long id = comment(writer, book, "Sẽ bị ẩn");
        Comment saved = comments.findById(id).orElseThrow();
        var request = new com.yomii_app.backend.dto.request.CommentUpdateRequest();
        request.setContent(saved.getContent());
        request.setStatus(false);
        context.getBean(com.yomii_app.backend.service.CommentService.class).updateComment(id, request);
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", writer))
                .andExpect(jsonPath("$.items[0].kind").value(Notice.COMMENT_HIDDEN))
                .andExpect(jsonPath("$.items[0].body").value(containsString("Sẽ bị ẩn")));
    }
}
