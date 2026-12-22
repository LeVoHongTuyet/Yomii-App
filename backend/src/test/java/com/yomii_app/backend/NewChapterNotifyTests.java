package com.yomii_app.backend;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.PushDevice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.push.NewChapterService;
import com.yomii_app.backend.push.PushMessage;
import com.yomii_app.backend.push.PushSender;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.PushDeviceRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.UserService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// F11: thông báo chương mới của truyện yêu thích
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notify;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Import(NewChapterNotifyTests.Outbox.class)
@Transactional
class NewChapterNotifyTests {
    static final String TOKEN = "ExponentPushToken[abc123]";

    @Autowired WebApplicationContext context;
    @Autowired Outbox outbox;
    @Autowired NewChapterService service;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired PushDeviceRepository devices;
    @Autowired UserService userService;
    @Autowired EntityManager entities;
    MockMvc mvc;

    @TestConfiguration
    static class Outbox {
        final List<PushMessage> sent = new ArrayList<>();
        final Set<String> gone = new HashSet<>();

        @Bean @Primary PushSender capturingSender() {
            return messages -> {
                sent.addAll(messages);
                Set<String> result = new HashSet<>();
                messages.forEach(m -> { if (gone.contains(m.to())) result.add(m.to()); });
                return result;
            };
        }
    }

    @BeforeEach void setUp() {
        outbox.sent.clear();
        outbox.gone.clear();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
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
        match.find();
        return "Bearer " + match.group(1);
    }

    private Story story(String title, boolean published) {
        var story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(published);
        story.setCoverImage("/uploads/covers/a.png");
        return stories.save(story);
    }

    private Chapter chapter(Story story, long number, boolean published) {
        var chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Mở đầu " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung " + number);
        chapter.setPublished(published);
        return chapters.saveAndFlush(chapter);
    }

    private void follow(String auth, Story story) throws Exception {
        mvc.perform(put("/api/v1/profile/favorites/" + story.getId()).param("enabled", "true").header("Authorization", auth)
                        )
                .andExpect(status().is2xxSuccessful());
    }

    private void registerDevice(String auth, String token) throws Exception {
        mvc.perform(put("/api/v1/profile/push-devices").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'token':'" + token + "'}")))
                .andExpect(status().isNoContent());
    }

    @Test void followersGetOnePushPerStoryWithTheLatestChapter() throws Exception {
        String reader = register("follower");
        String other = register("stranger");
        Story book = story("Truyện hay", true);
        Story unrelated = story("Truyện khác", true);
        follow(reader, book);
        registerDevice(reader, TOKEN);
        registerDevice(other, "ExpoPushToken[other]");

        chapter(book, 4, true);
        chapter(book, 5, true);
        chapter(book, 6, false);
        chapter(unrelated, 1, true);
        assertEquals(1, service.notifyPending());

        assertEquals(1, outbox.sent.size());
        PushMessage message = outbox.sent.get(0);
        assertEquals(TOKEN, message.to());
        assertEquals("Truyện hay", message.title());
        assertEquals("2 chương mới, mới nhất: Chương 5 - Mở đầu 5", message.body());
        assertEquals(book.getId(), message.data().get("storyId"));

        // Đã báo thì không báo lại; chương bản nháp được đăng sau thì báo riêng
        outbox.sent.clear();
        assertEquals(0, service.notifyPending());
        Chapter later = chapters.findAll().stream().filter(c -> c.getChapterNumber() == 6).findFirst().orElseThrow();
        later.setPublished(true);
        chapters.saveAndFlush(later);
        assertEquals(1, service.notifyPending());
        assertEquals("Chương 6 - Mở đầu 6", outbox.sent.get(0).body());
    }

    @Test void hiddenStoriesOldChaptersAndUnfollowedReadersAreSkipped() throws Exception {
        String reader = register("quiet");
        Story draft = story("Nháp", false);
        Story book = story("Đã đăng", true);
        follow(reader, book);
        registerDevice(reader, TOKEN);
        chapter(draft, 1, true);
        Chapter old = chapter(book, 1, true);
        old.setPublishedAt(LocalDateTime.now().minusDays(10));
        chapters.saveAndFlush(old);
        assertEquals(0, service.notifyPending());
        entities.refresh(old);
        assertNotNull(old.getNotifiedAt());

        // Bỏ yêu thích thì không nhận nữa
        mvc.perform(put("/api/v1/profile/favorites/" + book.getId()).param("enabled", "false").header("Authorization", reader)
                        )
                .andExpect(status().is2xxSuccessful());
        chapter(book, 2, true);
        assertEquals(0, service.notifyPending());
        assertTrue(outbox.sent.isEmpty());
    }

    @Test void devicesMoveBetweenAccountsAndUnknownOnesAreDropped() throws Exception {
        String first = register("firstuser");
        String second = register("seconduser");
        registerDevice(first, TOKEN);
        registerDevice(second, TOKEN);
        assertEquals(1, devices.count());
        assertEquals("seconduser", devices.findByToken(TOKEN).orElseThrow().getUser().getUsername());

        // Người khác không gỡ được máy không thuộc mình
        mvc.perform(delete("/api/v1/profile/push-devices").header("Authorization", first)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'token':'" + TOKEN + "'}")))
                .andExpect(status().isNoContent());
        assertEquals(1, devices.count());

        mvc.perform(put("/api/v1/profile/push-devices").header("Authorization", first)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'token':'not-a-token'}")))
                .andExpect(status().isBadRequest());

        // Expo báo máy đã gỡ app: xóa mã
        Story book = story("Truyện", true);
        follow(second, book);
        outbox.gone.add(TOKEN);
        chapter(book, 1, true);
        assertEquals(1, service.notifyPending());
        assertEquals(0, devices.count());
    }

    @Test void appCanAskForNewChaptersOfFavoritesSinceATime() throws Exception {
        String reader = register("poller");
        Story book = story("Theo dõi", true);
        follow(reader, book);
        long before = System.currentTimeMillis() - 1000;
        chapter(book, 1, true);
        chapter(book, 2, false);
        chapter(story("Không theo", true), 1, true);
        mvc.perform(get("/api/v1/profile/new-chapters").param("since", String.valueOf(before))
                        .header("Authorization", reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].storyTitle").value("Theo dõi"))
                .andExpect(jsonPath("$[0].chapterNumber").value(1));
        mvc.perform(get("/api/v1/profile/new-chapters").param("since", String.valueOf(System.currentTimeMillis() + 60000))
                        .header("Authorization", reader))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/profile/new-chapters")).andExpect(status().isUnauthorized());
    }

    @Test void permanentlyDeletingAUserRemovesItsDevices() throws Exception {
        String reader = register("leaving");
        registerDevice(reader, TOKEN);
        var user = devices.findByToken(TOKEN).orElseThrow().getUser();
        user.setDeletedAt(LocalDateTime.now());
        userService.deleteForceUser(user.getId());
        assertEquals(0, devices.count());
    }
}
