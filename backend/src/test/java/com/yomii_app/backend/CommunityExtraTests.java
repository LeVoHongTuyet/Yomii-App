package com.yomii_app.backend;

import com.yomii_app.backend.ai.GeminiClient;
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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Cộng đồng mở rộng: chống spam, chặn người dùng, nhãn tác giả, cảm nhận truyện
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:communityextra;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class CommunityExtraTests {
    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @MockitoBean GeminiClient gemini;
    MockMvc mvc;
    Story story;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        story = new Story();
        story.setTitle("Truyện cộng đồng");
        story.setType("NOVEL");
        story.setPublished(true);
        entities.persist(story);
        entities.flush();
    }

    static String json(String text) {
        return text.replace('\'', '"');
    }

    String register(String name) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','email':'" + name + "@example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','password':'example-pass-1'}")))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(match.find(), body);
        return "Bearer " + match.group(1);
    }

    org.springframework.test.web.servlet.ResultActions comment(String token, String text) throws Exception {
        return mvc.perform(post("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'" + text + "'}")));
    }

    User user(String username) {
        return entities.createQuery("select u from User u where u.username = :n", User.class)
                .setParameter("n", username).getSingleResult();
    }

    @Test
    void spamGuardLimitsRateAndRepeats() throws Exception {
        String token = register("spam_user");
        comment(token, "Hay quá").andExpect(status().isCreated());
        comment(token, "HAY QUÁ  ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("vừa gửi")));
        for (int i = 2; i <= 5; i++) comment(token, "Bình luận số " + i).andExpect(status().isCreated());
        comment(token, "Bình luận số 6").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message", containsString("chờ một phút")));
    }

    @Test
    void blockedUsersCommentsAndRepliesAreHidden() throws Exception {
        String me = register("blocker_a");
        String rude = register("rude_b");
        comment(rude, "Câu của người bị chặn").andExpect(status().isCreated());
        String mine = comment(me, "Câu của tôi").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        var idMatch = Pattern.compile("\"id\":(\\d+)").matcher(mine);
        assertTrue(idMatch.find());
        long myComment = Long.parseLong(idMatch.group(1));

        mvc.perform(put("/api/v1/users/blocker_a/block").header("Authorization", me)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/users/nobody_here/block").header("Authorization", me)).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/users/rude_b/block").header("Authorization", me)).andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/users/rude_b/block").header("Authorization", me)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/profile/blocks").header("Authorization", me))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].username").value("rude_b"));

        // Người chặn không thấy, người khác vẫn thấy
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", me))
                .andExpect(jsonPath("$[*].username", not(hasItem("rude_b"))));
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments"))
                .andExpect(jsonPath("$[*].username", hasItem("rude_b")));

        // Trả lời của người bị chặn: không đếm, không hiện, không gửi thông báo
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", rude)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'Trả lời gây sự','parentId':" + myComment + "}")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", me))
                .andExpect(jsonPath("$[?(@.id == " + myComment + ")].replies").value(hasItem(0)));
        mvc.perform(get("/api/v1/comments/" + myComment + "/replies").header("Authorization", me))
                .andExpect(jsonPath("$", hasSize(0)));
        long notices = entities.createQuery("select count(n) from Notice n where n.user.id = :u", Long.class)
                .setParameter("u", user("blocker_a").getId()).getSingleResult();
        assertEquals(0, notices);

        mvc.perform(delete("/api/v1/users/rude_b/block").header("Authorization", me)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/comments/" + myComment + "/replies").header("Authorization", me))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Autowired com.yomii_app.backend.community.CommentFilter bannedWords;

    org.springframework.test.web.servlet.ResultActions rate(String token, String body) throws Exception {
        return mvc.perform(put("/api/v1/stories/" + story.getId() + "/rating").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    @Test
    void reviewsAreWrittenListedAndReported() throws Exception {
        String a = register("rev_a");
        String b = register("rev_b");
        rate(a, "{'score':4,'review':'  Mạch truyện cuốn  '}").andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(4)).andExpect(jsonPath("$.myReview").value("Mạch truyện cuốn"))
                .andExpect(jsonPath("$.reviews").value(1));
        // Chỉ đổi sao thì giữ cảm nhận; chuỗi rỗng thì xóa
        rate(a, "{'score':5}").andExpect(jsonPath("$.myReview").value("Mạch truyện cuốn"));
        rate(b, "{'score':2}").andExpect(jsonPath("$.reviews").value(1)).andExpect(jsonPath("$.myReview").doesNotExist());
        bannedWords.add("chửi bậy", "admin");
        rate(b, "{'score':2,'review':'Đồ chửi bậy'}").andExpect(status().isBadRequest());
        rate(b, "{'score':2,'review':'" + "x".repeat(1001) + "'}").andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/reviews").header("Authorization", b))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].username").value("rev_a"))
                .andExpect(jsonPath("$[0].score").value(5)).andExpect(jsonPath("$[0].mine").value(false));

        long reviewId = entities.createQuery("select r.id from Rating r where r.user.username = 'rev_a'", Long.class).getSingleResult();
        String report = "{'type':'REVIEW','targetId':" + reviewId + ",'reason':'SPOILER'}";
        mvc.perform(post("/api/v1/reports").header("Authorization", a).contentType(MediaType.APPLICATION_JSON).content(json(report)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/reports").header("Authorization", b).contentType(MediaType.APPLICATION_JSON).content(json(report)))
                .andExpect(status().isCreated());
        var saved = entities.createQuery("select r from Report r where r.reviewId = :id", com.yomii_app.backend.entity.Report.class)
                .setParameter("id", reviewId).getSingleResult();
        assertEquals("Mạch truyện cuốn", saved.getReviewText());
        assertEquals("rev_a", saved.getReviewAuthor());
        mvc.perform(get("/admin/reports").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("mod").roles("MODERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Gỡ cảm nhận")))
                .andExpect(content().string(containsString("Mạch truyện cuốn")));
        mvc.perform(post("/admin/reports/" + saved.getId() + "/resolve").param("hideComment", "true")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("mod").roles("MODERATOR"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        entities.flush();
        entities.clear();
        var rating = entities.find(com.yomii_app.backend.entity.Rating.class, reviewId);
        assertNull(rating.getReview());
        assertEquals(5, rating.getScore());
        assertEquals(1L, entities.createQuery("select count(n) from Notice n where n.user.username = 'rev_a' and n.title like '%gỡ%'", Long.class).getSingleResult());
        rate(a, "{'score':5,'review':'Viết lại lịch sự'}").andExpect(status().isOk());

        // Người bị chặn: cảm nhận không hiện với người chặn
        mvc.perform(put("/api/v1/users/rev_a/block").header("Authorization", b)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/reviews").header("Authorization", b))
                .andExpect(jsonPath("$", hasSize(0)));

        // Bỏ đánh giá thì báo cáo cũ không làm lỗi
        mvc.perform(delete("/api/v1/stories/" + story.getId() + "/rating").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviews").value(0));
        entities.flush();
    }

    @Test
    void storyOwnerCommentsCarryAuthorTag() throws Exception {
        String owner = register("owner_c");
        String reader = register("reader_d");
        story.setOwnerId(user("owner_c").getId());
        entities.flush();
        comment(owner, "Cảm ơn mọi người").andExpect(status().isCreated()).andExpect(jsonPath("$.author").value(true));
        comment(reader, "Ra chương mới đi").andExpect(status().isCreated()).andExpect(jsonPath("$.author").value(false));
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments"))
                .andExpect(jsonPath("$[?(@.username == 'owner_c')].author").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.username == 'reader_d')].author").value(hasItem(false)));
    }
}
