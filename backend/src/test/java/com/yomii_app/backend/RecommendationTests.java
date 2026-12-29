package com.yomii_app.backend;

import com.yomii_app.backend.ai.GeminiClient;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.DailyRead;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.Rating;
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

import java.time.LocalDate;
import java.util.Set;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Gợi ý truyện theo thói quen đọc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recommend;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class RecommendationTests {
    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @MockitoBean GeminiClient gemini;
    MockMvc mvc;
    Category fantasy;
    Category romance;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        fantasy = category("Huyền huyễn");
        romance = category("Ngôn tình");
    }

    Category category(String name) {
        Category c = new Category();
        c.setName(name);
        c.setSlug(name.toLowerCase().replace(' ', '-') + System.nanoTime());
        c.setStatus(true);
        entities.persist(c);
        return c;
    }

    Story story(String title, Category category, long views) {
        Story s = new Story();
        s.setTitle(title);
        s.setType("NOVEL");
        s.setPublished(true);
        s.setViewCount(views);
        s.setCategories(new java.util.HashSet<>(Set.of(category)));
        entities.persist(s);
        return s;
    }

    String register(String name) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(("{'username':'" + name + "','email':'" + name + "@example.com','password':'example-pass-1'}").replace('\'', '"')))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(("{'username':'" + name + "','password':'example-pass-1'}").replace('\'', '"')))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(match.find(), body);
        return "Bearer " + match.group(1);
    }

    User user(String username) {
        return entities.createQuery("select u from User u where u.username = :n", User.class).setParameter("n", username).getSingleResult();
    }

    void read(User u, Story s, int chapters) {
        for (int i = 0; i < chapters; i++) entities.persist(new DailyRead(u.getId(), LocalDate.now(), s.getId() * 100 + i, s.getId()));
    }

    @Test
    void recommendsByGenreAndCoReading() throws Exception {
        Story dragon = story("Rồng lửa", fantasy, 10);
        Story sword = story("Kiếm tiên", fantasy, 5);
        Story magic = story("Pháp sư nhỏ", fantasy, 1);
        Story love = story("Tình đầu", romance, 9000);
        Story hate = story("Phép thuật dở", fantasy, 50);
        Story hidden = story("Truyện ẩn", fantasy, 100);
        hidden.setPublished(false);

        // Chưa đăng nhập: truyện thịnh hành
        mvc.perform(get("/api/v1/recommendations").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].story.title").value("Tình đầu")).andExpect(jsonPath("$[0].reason").value("Đang thịnh hành"));

        String token = register("rec_me");
        User me = user("rec_me");
        register("rec_other");
        User other = user("rec_other");
        read(me, dragon, 5);
        Favorite fav = new Favorite();
        fav.setUser(me);
        fav.setStory(dragon);
        entities.persist(fav);
        Rating bad = new Rating();
        bad.setUser(me);
        bad.setStory(hate);
        bad.setScore(1);
        entities.persist(bad);
        // Người đọc khác cũng đọc "Rồng lửa" và "Pháp sư nhỏ"
        read(other, dragon, 2);
        read(other, magic, 3);
        entities.flush();

        String body = mvc.perform(get("/api/v1/recommendations").param("size", "10").header("Authorization", token))
                .andExpect(status().isOk())
                // Đã đọc, chấm điểm thấp, chưa đăng thì không gợi ý
                .andExpect(jsonPath("$[*].story.title", not(hasItem("Rồng lửa"))))
                .andExpect(jsonPath("$[*].story.title", not(hasItem("Phép thuật dở"))))
                .andExpect(jsonPath("$[*].story.title", not(hasItem("Truyện ẩn"))))
                // Người đọc chung đẩy "Pháp sư nhỏ" lên đầu dù ít lượt xem
                .andExpect(jsonPath("$[0].story.title").value("Pháp sư nhỏ"))
                .andExpect(jsonPath("$[0].reason").value("Người đọc \"Rồng lửa\" cũng đọc"))
                .andExpect(jsonPath("$[1].story.title").value("Kiếm tiên"))
                .andExpect(jsonPath("$[1].reason").value("Vì bạn hay đọc Huyền huyễn"))
                .andReturn().getResponse().getContentAsString();
        // Thể loại khác vẫn có thể được bù ở cuối (thịnh hành)
        assertTrue(body.indexOf("Tình đầu") > body.indexOf("Kiếm tiên"), body);
    }
}
