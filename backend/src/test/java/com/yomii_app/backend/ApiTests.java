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
                        .andExpect(jsonPath("$[0].content").value("Hello"));
                comment.setStatus(false);
                mvc.perform(get(path)).andExpect(jsonPath("$.length()").value(0));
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

    @Test void readersOnlySeePublishedContentAndViewsIncrease() throws Exception {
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

        entities.clear();
        assertEquals(1L, stories.findById(open.getId()).orElseThrow().getViewCount());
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
