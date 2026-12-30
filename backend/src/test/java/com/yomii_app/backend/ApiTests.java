package com.yomii_app.backend;

import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:api;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.yomii_app.backend.ApiTests$SqlCapture",
        "app.upload-dir=target/test-uploads"
})
@Transactional
class ApiTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired jakarta.persistence.EntityManager entities;
    MockMvc mvc;

    public static class SqlCapture implements org.hibernate.resource.jdbc.spi.StatementInspector {
        static final ThreadLocal<java.util.List<String>> statements = new ThreadLocal<>();

        @Override
        public String inspect(String sql) {
            var captured = statements.get();
            if (captured != null) captured.add(sql);
            return sql;
        }
    }

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static String json(String text) {
        return text.replace('\'', '"');
    }

    private String register() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'reader1','email':'Reader1@Example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.username").value("reader1"));
        return login("example-pass-1");
    }

    private String login(String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'READER1','password':'" + password + "'}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        match.find();
        return "Bearer " + match.group(1);
    }

    @Test void unknownApiRoutesAndWrongMethodsDoNotRequireCredentials() throws Exception {
        mvc.perform(get("/api/v1/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy đường dẫn."));
        mvc.perform(post("/api/v1/profile/nope"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.message").value("Phương thức yêu cầu không được hỗ trợ."));
        mvc.perform(post("/api/v1/profile"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/profile/avatar").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/profile").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test void checkInRewardsCoinsOncePerDay() throws Exception {
        String token = register();
        int today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).getDayOfWeek().getValue() - 1;
        int reward = java.util.List.of(10, 10, 10, 10, 10, 15, 30).get(today);
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coins").value(0))
                .andExpect(jsonPath("$.vipUntil").doesNotExist())
                .andExpect(jsonPath("$.checkIn.done").value(false)).andExpect(jsonPath("$.checkIn.today").value(today));
        mvc.perform(post("/api/v1/profile/check-in").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coins").value(reward))
                .andExpect(jsonPath("$.checkIn.done").value(true))
                .andExpect(jsonPath("$.checkIn.days[" + today + "]").value(true));
        mvc.perform(post("/api/v1/profile/check-in").header("Authorization", token))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.coins").value(reward));
        mvc.perform(post("/api/v1/profile/check-in")).andExpect(status().isUnauthorized());
    }

    @Test void profileUpdateKeepsOmittedFieldsAndClearsExplicitNulls() throws Exception {
        String token = register();
        String profile = "/api/v1/profile";
        mvc.perform(put(profile).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'firstName':'An','lastName':'Nguyễn','dob':'2000-01-02'}")))
                .andExpect(status().isOk());
        mvc.perform(put(profile).header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("An"))
                .andExpect(jsonPath("$.lastName").value("Nguyễn")).andExpect(jsonPath("$.dob").value("2000-01-02"));
        mvc.perform(put(profile).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'firstName':'Bình'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Bình"))
                .andExpect(jsonPath("$.lastName").value("Nguyễn")).andExpect(jsonPath("$.dob").value("2000-01-02"));
        mvc.perform(put(profile).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'lastName':null,'dob':null}")))
                .andExpect(status().isOk());
        mvc.perform(put(profile).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'dob':'2999-01-01'}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.dob").exists());
        entities.flush();
        entities.clear();
        mvc.perform(get(profile).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Bình"))
                .andExpect(jsonPath("$.lastName").doesNotExist()).andExpect(jsonPath("$.dob").doesNotExist());
    }

    @Test void registerLoginAndEditProfile() throws Exception {
        String token = register();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'Reader1','email':'other@example.com','password':'example-pass-1'}")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'reader2','email':'READER1@example.com','password':'example-pass-1'}")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'ab','email':'not-an-email','password':'short'}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.email").exists());
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("reader1@example.com"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'reader1','password':'wrong-pass'}")))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/profile").header("Authorization", "Bearer abc"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/profile").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'firstName':'An'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("An"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test void reusingCurrentPasswordIsRejectedAndKeepsTokenValid() throws Exception {
        String token = register();
        mvc.perform(put("/api/v1/profile/password").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'currentPassword':'example-pass-1','newPassword':'example-pass-1'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mật khẩu mới phải khác mật khẩu hiện tại."));
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/v1/profile").header("Authorization", token)).andExpect(status().isOk());
    }

    @Test void changedPasswordAndDeletedAccountRevokeToken() throws Exception {
        String token = register();
        mvc.perform(put("/api/v1/profile/password").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'currentPassword':'example-pass-1','newPassword':'example-pass-2'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
        mvc.perform(get("/api/v1/profile").header("Authorization", token)).andExpect(status().isUnauthorized());

        String fresh = login("example-pass-2");
        users.findByUsernameIgnoreCaseAndDeletedAtIsNull("reader1").orElseThrow().setDeletedAt(LocalDateTime.now());
        mvc.perform(get("/api/v1/profile").header("Authorization", fresh)).andExpect(status().isUnauthorized());
    }

    @Test void appTokenCannotOpenAdminPages() throws Exception {
        String token = register();
        mvc.perform(get("/admin/users").header("Authorization", token)).andExpect(status().is3xxRedirection());
    }

    @Test void comicChapterReturnsPagesInOrderWithFullAddress() throws Exception {
        Story comic = story("Tranh", true);
        comic.setType("COMIC");
        Chapter chapter = chapter(comic, 1, true);
        for (int number : new int[]{2, 1}) {
            var page = new ChapterPage();
            page.setChapter(chapter);
            page.setPageNumber(number);
            page.setImageUrl("/uploads/pages/" + number + ".png");
            entities.persist(page);
        }
        mvc.perform(get("/api/v1/chapters/" + chapter.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.pages[0].imageUrl").value("http://localhost/uploads/pages/1.png"))
                .andExpect(jsonPath("$.pages[1].number").value(2));
    }

    @Test void followStoryAndRestoreFavorite() throws Exception {
        var token = register();
        var book = story("Book", true);
        String url = "/api/v1/profile/favorites/" + book.getId();
        mvc.perform(put(url + "?enabled=true")).andExpect(status().isUnauthorized());
        for (boolean enabled : new boolean[]{true, true, false, true}) {
            mvc.perform(put(url + "?enabled=" + enabled).header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/profile/activity").header("Authorization", token))
                    .andExpect(jsonPath("$.favorites.length()").value(enabled ? 1 : 0));
        }
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments")).andExpect(status().isOk());
    }

    @Test void profileActivityIncludesOnlyPublishedStories() throws Exception {
        mvc.perform(get("/api/v1/profile/activity")).andExpect(status().isUnauthorized());
        String token = register();
        User reader = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("reader1").orElseThrow();
        for (Story book : java.util.List.of(story("Public", true), story("Draft", false))) {
            Favorite favorite = new Favorite();
            favorite.setUser(reader);
            favorite.setStory(book);
            entities.persist(favorite);
            Comment comment = new Comment();
            comment.setUser(reader);
            comment.setStory(book);
            comment.setContent("Hello");
            comment.setStatus(true);
            entities.persist(comment);
            String path = "/api/v1/stories/" + book.getId() + "/comments";
            if (book.getPublished()) {
                mvc.perform(get(path)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.items[0].content").value("Hello"));
                comment.setStatus(false);
                mvc.perform(get(path)).andExpect(jsonPath("$.items.length()").value(0))
                        .andExpect(jsonPath("$.total").value(0));
                comment.setStatus(true);
            } else {
                mvc.perform(get(path)).andExpect(status().isNotFound());
            }
        }
        mvc.perform(get("/api/v1/profile/activity").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorites.length()").value(1))
                .andExpect(jsonPath("$.favorites[0].title").value("Public"))
                .andExpect(jsonPath("$.comments.length()").value(1))
                .andExpect(jsonPath("$.comments[0].content").value("Hello"));
    }

    @Test void commentsArePagedAndSorted() throws Exception {
        register();
        User reader = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("reader1").orElseThrow();
        Story book = story("Nhiều bình luận", true);
        for (int i = 1; i <= 7; i++) {
            Comment comment = new Comment();
            comment.setUser(reader);
            comment.setStory(book);
            comment.setContent("Bình luận " + i);
            comment.setStatus(true);
            entities.persist(comment);
        }
        entities.flush();
        String path = "/api/v1/stories/" + book.getId() + "/comments";
        mvc.perform(get(path + "?sort=new&size=5")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.total").value(7))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.items[0].content").value("Bình luận 7"))
                .andExpect(jsonPath("$.items[0].username").value("reader1"))
                .andExpect(jsonPath("$.items[0].createdAt").exists())
                .andExpect(jsonPath("$.items[0].mine").value(false));
        mvc.perform(get(path + "?sort=new&page=1&size=5")).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.items[1].content").value("Bình luận 1"));
        mvc.perform(get(path + "?size=3")).andExpect(jsonPath("$.items[0].content").value("Bình luận 1"));
        mvc.perform(get(path + "?page=-1&size=999")).andExpect(jsonPath("$.items.length()").value(7));
        mvc.perform(get(path + "?size=0")).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test void readersReplyLikeReportAndDeleteComments() throws Exception {
        Story book = story("Truyện có bình luận", true);
        String owner = register();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'reader2','email':'reader2@example.com','password':'example-pass-2'}")))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'reader2','password':'example-pass-2'}")))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        match.find();
        String other = "Bearer " + match.group(1);
        String list = "/api/v1/stories/" + book.getId() + "/comments";

        Long root = id(mvc.perform(post(list).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'content':'Gốc'}"))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        Long reply = id(mvc.perform(post(list).header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'content':'Trả lời','parentId':" + root + "}"))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentId").value(root.intValue())).andReturn().getResponse().getContentAsString());
        // Trả lời một câu trả lời vẫn gắn vào bình luận gốc
        mvc.perform(post(list).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'content':'Trả lời lần hai','parentId':" + reply + "}")))
                .andExpect(jsonPath("$.parentId").value(root.intValue()));
        mvc.perform(get(list)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items[0].replyCount").value(2));
        mvc.perform(get("/api/v1/comments/" + root + "/replies")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].content").value("Trả lời"));

        String like = "/api/v1/comments/" + root + "/like";
        mvc.perform(put(like + "?enabled=true")).andExpect(status().isUnauthorized());
        for (String token : new String[]{other, other, owner}) {
            mvc.perform(put(like + "?enabled=true").header("Authorization", token)).andExpect(status().isOk());
        }
        mvc.perform(get(list + "?sort=top").header("Authorization", other))
                .andExpect(jsonPath("$.items[0].likeCount").value(2)).andExpect(jsonPath("$.items[0].liked").value(true))
                .andExpect(jsonPath("$.items[0].mine").value(false));
        mvc.perform(put(like + "?enabled=false").header("Authorization", other))
                .andExpect(jsonPath("$.liked").value(false)).andExpect(jsonPath("$.likeCount").value(1));

        String report = "/api/v1/comments/" + root + "/report";
        mvc.perform(post(report).header("Authorization", owner)).andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(report).header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                    .content(json("{'reason':'Spam'}"))).andExpect(status().isNoContent());
        }
        assertEquals(1L, entities.createQuery("select count(r) from CommentReport r", Long.class).getSingleResult());

        mvc.perform(delete("/api/v1/comments/" + root).header("Authorization", other)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/comments/" + root).header("Authorization", owner)).andExpect(status().isNoContent());
        mvc.perform(get(list)).andExpect(jsonPath("$.items.length()").value(0)).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/comments/" + root + "/replies")).andExpect(status().isNotFound());
    }

    private static Long id(String json) {
        var match = Pattern.compile("\"id\":(\\d+)").matcher(json);
        match.find();
        return Long.valueOf(match.group(1));
    }

    private Story story(String title, boolean published) {
        var story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(published);
        story.setCoverImage("/uploads/covers/a.png");
        return stories.save(story);
    }

    @Test void updatesShowOnlyLatestPublicChapterPerStory() throws Exception {
        Story book = story("Book", true);
        book.setType("NOVEL");
        chapter(book, 1, true);
        chapter(book, 5, true);
        chapter(book, 6, false);
        chapter(book, 7, true).setDeletedAt(java.time.LocalDateTime.now());
        chapter(story("Draft", false), 1, true);
        Story comic = story("Comic", true);
        comic.setType("COMIC");
        chapter(comic, 2, true);
        entities.flush();
        mvc.perform(get("/api/v1/stories/updates?type=NOVEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].story.title").value("Book"))
                .andExpect(jsonPath("$.items[0].chapterNumber").value(5))
                .andExpect(jsonPath("$.items[0].updatedAt").isNotEmpty());
        mvc.perform(get("/api/v1/stories/updates?size=1"))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].chapterNumber").value(2));
    }

    @Test void libraryReturnsPublishedChapterIdsInReadingOrder() throws Exception {
        Story book = story("Public", true);
        Story draft = story("Draft", false);
        Chapter last = chapter(book, 10, true);
        chapter(book, 4, false);
        chapter(book, 3, true).setDeletedAt(java.time.LocalDateTime.now());
        Chapter first = chapter(book, 1, true);
        mvc.perform(get("/api/v1/stories/library").param("ids", book.getId() + "," + draft.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].chapterIds.length()").value(2))
                .andExpect(jsonPath("$[0].chapterIds[0]").value(first.getId()))
                .andExpect(jsonPath("$[0].chapterIds[1]").value(last.getId()));
    }

    private Chapter chapter(Story story, long number, boolean published) {
        var chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung " + number);
        chapter.setPublished(published);
        return chapters.save(chapter);
    }

    @Test void readersOnlySeePublishedContentAndOnlyAuthenticatedViewsCountOncePerStory() throws Exception {
        Story open = story("Công khai", true);
        Story draft = story("Bản nháp", false);
        Chapter first = chapter(open, 1, true);
        Chapter hidden = chapter(open, 2, false);
        Chapter third = chapter(open, 3, true);
        Chapter inDraft = chapter(draft, 1, true);

        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/stories").param("keyword", "công").param("type", "NOVEL").param("sort", "views"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].coverImage").value("http://localhost/uploads/covers/a.png"));
        mvc.perform(get("/api/v1/stories/" + open.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chapterCount").value(2));
        mvc.perform(get("/api/v1/stories/" + draft.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/chapters/" + hidden.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/chapters/" + inDraft.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/chapters/" + first.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").value("Nội dung 1"))
                .andExpect(jsonPath("$.nextChapterId").value(third.getId().intValue()));

        var view = "/api/v1/chapters/{id}/view";
        mvc.perform(post(view, first.getId())).andExpect(status().isUnauthorized());
        String token = register();
        mvc.perform(get("/api/v1/chapters/{id}", first.getId()).header("Authorization", token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/stories/{id}", open.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.story.viewCount").value(0));

        mvc.perform(post(view, hidden.getId()).header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(post(view, inDraft.getId()).header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(post(view, first.getId()).header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(post(view, first.getId()).header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(post(view, third.getId()).header("Authorization", token)).andExpect(status().isNoContent());
        entities.clear();
        assertEquals(1L, stories.findById(open.getId()).orElseThrow().getViewCount());
    }

    @Test void trendingPaginationKeepsItsOrderWhenViewCountsChange() throws Exception {
        Story first = story("A", true);
        first.setViewCount(30L);
        Story second = story("B", true);
        second.setViewCount(20L);
        Story third = story("C", true);
        third.setViewCount(10L);
        String path = "/api/v1/stories";
        String body = mvc.perform(get(path).param("sort", "views").param("size", "2").param("snapshot", "new"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].title").value("A"))
                .andExpect(jsonPath("$.items[1].title").value("B"))
                .andReturn().getResponse().getContentAsString();
        String snapshot = snapshotToken(body);
        third.setViewCount(40L);
        entities.flush();

        mvc.perform(get(path).param("sort", "views").param("size", "2").param("page", "1").param("snapshot", snapshot))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("C"))
                .andExpect(jsonPath("$.items[0].viewCount").value(40));
        mvc.perform(get(path).param("sort", "views").param("size", "2").param("snapshot", "new"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].title").value("C"));
        mvc.perform(get(path).param("sort", "views").param("size", "2").param("keyword", "B").param("snapshot", snapshot))
                .andExpect(status().isConflict());
    }

    @Test void updatePaginationKeepsItsOrderWhenAnotherChapterIsPublished() throws Exception {
        Story old = story("Truyện cũ", true);
        chapter(old, 1, true);
        chapter(story("Truyện mới", true), 1, true);
        String path = "/api/v1/stories/updates";
        String body = mvc.perform(get(path).param("size", "1").param("snapshot", "new"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].story.title").value("Truyện mới"))
                .andReturn().getResponse().getContentAsString();
        chapter(old, 2, true);
        mvc.perform(get(path).param("size", "1").param("page", "1").param("snapshot", snapshotToken(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].story.title").value("Truyện cũ"))
                .andExpect(jsonPath("$.items[0].chapterNumber").value(2));
    }

    private static String snapshotToken(String body) {
        var match = Pattern.compile("\"snapshot\":\"([^\"]+)\"").matcher(body);
        org.junit.jupiter.api.Assertions.assertTrue(match.find(), body);
        return match.group(1);
    }

    @Test void storySearchTreatsSqlWildcardsAsLiteralCharacters() throws Exception {
        story("Giảm 50%", true);
        story("Mục_A", true);
        story("Ghi chú!", true);
        story("Mục A", true);
        story("Bản nháp 50%", false);

        for (String[] example : java.util.List.of(new String[]{"%", "Giảm 50%"},
                new String[]{" _a ", "Mục_A"}, new String[]{"!", "Ghi chú!"})) {
            mvc.perform(get("/api/v1/stories").param("keyword", example[0]))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].title").value(example[1]));
        }
    }

    @Test void storyListLoadsCategoriesForThePageInOneQuery() throws Exception {
        Category filter = new Category();
        filter.setName("Phiêu lưu");
        filter.setStatus(true);
        entities.persist(filter);
        Category hidden = new Category();
        hidden.setName("Thể loại ẩn");
        hidden.setStatus(false);
        entities.persist(hidden);
        Long firstId = null;
        Long lastId = null;
        for (int i = 1; i <= 21; i++) {
            Story book = story("Truyện " + i, true);
            book.getCategories().add(filter);
            book.getCategories().add(hidden);
            book.setViewCount((long) i);
            if (i == 1) lastId = book.getId();
            if (i == 21) firstId = book.getId();
        }
        story("Ngoài thể loại", true);
        entities.flush();
        entities.clear();

        var sql = new java.util.ArrayList<String>();
        SqlCapture.statements.set(sql);
        try {
            mvc.perform(get("/api/v1/stories").param("category", filter.getId().toString())
                            .param("size", "20").param("sort", "views"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(21))
                    .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items.length()").value(20))
                    .andExpect(jsonPath("$.items[0].id").value(firstId.intValue()))
                    .andExpect(jsonPath("$.items[0].categories.length()").value(1))
                    .andExpect(jsonPath("$.items[0].categories[0].id").value(filter.getId().intValue()));
            assertEquals(3, sql.size(), sql.toString()); // Trang truyện, tổng số, thể loại của cả trang.
        } finally {
            SqlCapture.statements.remove();
        }
        // Danh sách thể loại kèm số truyện đang hiện; thể loại nằm trong truyện thì không có số này
        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Phiêu lưu')].storyCount").value(21))
                .andExpect(jsonPath("$[?(@.name == 'Thể loại ẩn')]").isEmpty());
        mvc.perform(get("/api/v1/stories").param("category", filter.getId().toString()).param("size", "1"))
                .andExpect(jsonPath("$.items[0].categories[0].storyCount").doesNotExist())
                .andExpect(jsonPath("$.items[0].summary").doesNotExist());
        Story described = story("Có giới thiệu", true);
        described.setDescription("  Một chú mèo đi lạc  ");
        entities.flush();
        mvc.perform(get("/api/v1/stories").param("keyword", "Có giới thiệu"))
                .andExpect(jsonPath("$.items[0].summary").value("Một chú mèo đi lạc"));

        entities.clear();
        mvc.perform(get("/api/v1/stories").param("category", filter.getId().toString())
                        .param("size", "20").param("page", "1").param("sort", "views"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(lastId.intValue()));
    }

    @Test void librarySyncRestoresProgressAndVisitsAcrossSessions() throws Exception {
        Story book = story("Đang đọc", true);
        Story viewed = story("Đã xem", true);
        Chapter first = chapter(book, 1, true);
        Chapter second = chapter(book, 2, true);
        String path = "/api/v1/profile/library";
        String phone = register();
        String tablet = login("example-pass-1");
        long since = System.currentTimeMillis() - 10_000;
        mvc.perform(get(path)).andExpect(status().isUnauthorized());

        mvc.perform(put(path).header("Authorization", phone).contentType(MediaType.APPLICATION_JSON).content("""
                {"history":[{"id":%d,"percent":35,"readAt":%d}],"visits":[{"storyId":%d,"viewedAt":%d}]}
                """.formatted(first.getId(), since, viewed.getId(), since))).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization", tablet))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[0].percent").value(35))
                .andExpect(jsonPath("$.visits[0].storyId").value(viewed.getId().intValue()));

        mvc.perform(put(path).header("Authorization", tablet).contentType(MediaType.APPLICATION_JSON).content("""
                {"history":[{"id":%d,"percent":5,"readAt":%d}]}
                """.formatted(first.getId(), since + 1_000)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.history[0].percent").value(35));
        mvc.perform(put(path).header("Authorization", tablet).contentType(MediaType.APPLICATION_JSON).content("""
                {"history":[{"id":%d,"percent":75,"readAt":%d}]}
                """.formatted(second.getId(), since + 2_000)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.history[0].id").value(second.getId().intValue()));
        mvc.perform(put(path).header("Authorization", phone).contentType(MediaType.APPLICATION_JSON).content("""
                {"history":[{"id":%d,"percent":100,"readAt":%d}]}
                """.formatted(first.getId(), since)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.history[0].percent").value(75))
                .andExpect(jsonPath("$.history.length()").value(1));

        mvc.perform(delete(path + "/visits").header("Authorization", tablet))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visits").isEmpty());
        mvc.perform(put(path).header("Authorization", phone).contentType(MediaType.APPLICATION_JSON).content("""
                {"visits":[{"storyId":%d,"viewedAt":%d}]}
                """.formatted(viewed.getId(), since)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visits").isEmpty())
                .andExpect(jsonPath("$.history[0].id").value(second.getId().intValue()));
    }

    @Test void signedInReaderCanCommentAndRecordReadingHistory() throws Exception {
        Story book = story("Truyện công khai", true);
        Chapter first = chapter(book, 1, true);
        Chapter second = chapter(book, 2, true);
        Chapter draft = chapter(book, 3, false);
        Story hidden = story("Truyện nháp", false);
        Chapter hiddenChapter = chapter(hidden, 1, true);
        String comments = "/api/v1/stories/{id}/comments";
        String history = "/api/v1/profile/reading-history/{id}";
        String body = json("{'content':'  Truyện hay!  '}");

        mvc.perform(post(comments, book.getId()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(history, first.getId())).andExpect(status().isUnauthorized());
        String token = register();
        mvc.perform(post(comments, book.getId()).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'   '}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.content").exists());
        mvc.perform(post(comments, hidden.getId()).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(post(comments, book.getId()).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.username").value("reader1"))
                .andExpect(jsonPath("$.content").value("Truyện hay!")).andExpect(jsonPath("$.mine").value(true));
        mvc.perform(get(comments, book.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].content").value("Truyện hay!"));
        mvc.perform(get("/api/v1/profile/activity").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments[0].storyId").value(book.getId().intValue()));

        for (Long chapterId : new Long[]{first.getId(), first.getId(), second.getId()}) {
            mvc.perform(put(history, chapterId).header("Authorization", token)).andExpect(status().isNoContent());
        }
        mvc.perform(put(history, draft.getId()).header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(put(history, hiddenChapter.getId()).header("Authorization", token)).andExpect(status().isNotFound());
        var entries = entities.createQuery("select h from ReadingHistory h", ReadingHistory.class).getResultList();
        assertEquals(1, entries.size());
        assertEquals(book.getId(), entries.getFirst().getStory().getId());
        assertEquals(second.getId(), entries.getFirst().getChapter().getId());
        assertEquals("reader1", entries.getFirst().getUser().getUsername());
    }

    @Test void novelEndpointsOnlySelectContentWhenReadingOneChapter() throws Exception {
        Story book = story("Truyện chữ dài", true);
        Chapter first = chapter(book, 1, true);
        chapter(book, 2, false);
        chapter(book, 3, true).setDeletedAt(LocalDateTime.now());
        Chapter last = chapter(book, 4, true);
        entities.flush();
        entities.clear();

        var sql = new java.util.ArrayList<String>();
        var chapterContent = Pattern.compile("(?i)\\bselect\\b.*\\.content\\b.*\\bfrom chapter\\b");
        SqlCapture.statements.set(sql);
        try {
            mvc.perform(get("/api/v1/stories/{id}", book.getId()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.chapterCount").value(2));
            mvc.perform(get("/api/v1/stories/{id}/chapters", book.getId()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].id").value(first.getId().intValue()))
                    .andExpect(jsonPath("$[1].id").value(last.getId().intValue()));
            assertEquals(0, sql.stream().filter(s -> chapterContent.matcher(s).find()).count(), sql.toString());

            sql.clear();
            mvc.perform(get("/api/v1/chapters/{id}", last.getId()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content").value("Nội dung 4"))
                    .andExpect(jsonPath("$.previousChapterId").value(first.getId().intValue()));
            assertEquals(1, sql.stream().filter(s -> chapterContent.matcher(s).find()).count(), sql.toString());
        } finally {
            SqlCapture.statements.remove();
        }
    }

    @Test void uploadAndRemoveProfileImages() throws Exception {
        String token = register();
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.avatar").doesNotExist()).andExpect(jsonPath("$.cover").doesNotExist());

        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
        mvc.perform(multipart("/api/v1/profile/avatar").file(new MockMultipartFile("image", "a.png", "image/png", png.toByteArray()))
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").value(org.hamcrest.Matchers.matchesPattern("http://localhost/uploads/avatars/[a-f0-9-]+\\.png")));
        mvc.perform(multipart("/api/v1/profile/cover").file(new MockMultipartFile("image", "c.txt", "text/plain", "hello".getBytes()))
                        .header("Authorization", token))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/profile/avatar").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.avatar").doesNotExist());
    }
}
