package com.yomii_app.backend;

import com.yomii_app.backend.community.AuthorService;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.payment.CoinSettings;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Các chức năng đề xuất thêm (25/12): GM12–GM20, GA11–GA16
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:proposals;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key=",
        "app.vnpay.tmn-code=TESTCODE",
        "app.vnpay.hash-secret=test-hash-secret"
})
@Transactional
class ProposalFeatureTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired UserRepository users;
    @Autowired EntityManager entities;
    @Autowired CoinSettings settings;
    @Autowired AuthorService authors;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        settings.clearCache();
    }

    // Cài đặt lưu trong giao dịch test bị hoàn tác, bộ nhớ đệm thì không
    @AfterEach void resetSettings() {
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

    private User account(String name) {
        entities.flush();
        entities.clear();
        return users.findByUsernameIgnoreCaseAndDeletedAtIsNull(name).orElseThrow();
    }

    private void giveCoins(String name, long coins) {
        User user = account(name);
        user.setCoins(coins);
        users.saveAndFlush(user);
    }

    private Story story(String title, String author) {
        Story story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(true);
        story.setStatus("Đang cập nhật");
        story.setAuthorName(author);
        story.setDescription("Giới thiệu");
        return stories.saveAndFlush(story);
    }

    private Chapter chapter(Story story, long number, boolean early) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung " + number);
        chapter.setPublished(true);
        if (early) {
            chapter.setEarlyAccess(true);
            chapter.setCoinPrice(50);
            chapter.setFreeAt(LocalDateTime.now().plusDays(3));
        }
        return chapters.saveAndFlush(chapter);
    }

    private void comment(String auth, Long storyId, String body, int expected) throws Exception {
        mvc.perform(post("/api/v1/stories/" + storyId + "/comments").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().is(expected));
    }

    private Long lastCommentId() {
        return entities.createQuery("select max(c.id) from Comment c", Long.class).getSingleResult();
    }

    @Test void newAdminPagesRenderWithSidebarLinks() throws Exception {
        var admin = user("boss").roles("ADMIN");
        mvc.perform(post("/admin/coin-packs").with(admin).with(csrf()).param("name", "Gói KM").param("price", "20000")
                .param("sortOrder", "0").param("active", "true").param("bonusPercent", "10")
                .param("bonusFrom", "2026-01-01T00:00").param("bonusUntil", "2099-01-01T00:00"));
        mvc.perform(get("/admin/coin-packs").with(admin)).andExpect(status().isOk()).andExpect(content().string(containsString("+10% xu")));
        for (String page : List.of("/admin/coin-settings", "/admin/gift-codes", "/admin/complaints", "/admin/banned-words")) {
            mvc.perform(get(page).with(admin)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Cài đặt xu"))).andExpect(content().string(containsString("Khiếu nại")));
        }
        mvc.perform(get("/admin/banned-words").with(user("mod").roles("MODERATOR"))).andExpect(status().isOk());
        mvc.perform(get("/admin/gift-codes").with(user("mod").roles("MODERATOR"))).andExpect(status().isForbidden());
    }

    // ---------- GA13 ----------
    @Test void adminChangesUnlockPriceAndRewards() throws Exception {
        var admin = user("boss").roles("ADMIN");
        mvc.perform(post("/admin/coin-settings").with(admin).with(csrf()).param("unlockPrice", "30")
                        .param("checkinRewards", "5,5").param("bundleDiscount", "10").param("missionReadTarget", "3")
                        .param("missionRead", "10").param("missionComment", "10").param("missionRate", "10"))
                .andExpect(flash().attribute("formError", containsString("đúng 7 mức")));
        mvc.perform(post("/admin/coin-settings").with(admin).with(csrf()).param("unlockPrice", "30")
                        .param("checkinRewards", "15, 15, 15, 25, 25, 25, 60").param("bundleDiscount", "20").param("missionReadTarget", "2")
                        .param("missionRead", "7").param("missionComment", "8").param("missionRate", "9"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(30, settings.unlockPrice());
        mvc.perform(get("/admin/coin-settings").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("15,15,15,25,25,25,60")));
        mvc.perform(get("/admin/coin-settings").with(user("ed").roles("EDITOR"))).andExpect(status().isForbidden());

        Story book = story("Truyện giá mới", "Tác giả A");
        Chapter early = chapter(book, 6, true);
        String auth = register("pricey");
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/chapters").header("Authorization", auth))
                .andExpect(jsonPath("$[0].price").value(30));
        giveCoins("pricey", 40);
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coins").value(10));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", auth))
                .andExpect(jsonPath("$.coins").value(15)).andExpect(jsonPath("$.status.week[6].coins").value(60));
    }

    // ---------- GM12 ----------
    @Test void dailyMissionsTrackReadingCommentsAndRatings() throws Exception {
        String auth = register("tasker");
        Story book = story("Truyện nhiệm vụ", "Tác giả B");
        List<Chapter> list = List.of(chapter(book, 1, false), chapter(book, 2, false), chapter(book, 3, false));
        mvc.perform(get("/api/v1/wallet/missions").header("Authorization", auth))
                .andExpect(jsonPath("$", hasSize(3))).andExpect(jsonPath("$[0].key").value("READ"))
                .andExpect(jsonPath("$[0].progress").value(0)).andExpect(jsonPath("$[0].target").value(3));
        mvc.perform(post("/api/v1/wallet/missions/READ/claim").header("Authorization", auth))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("chưa hoàn thành")));

        for (Chapter c : list) mvc.perform(post("/api/v1/chapters/" + c.getId() + "/view").header("Authorization", auth));
        // Mở lại cùng chương không tính thêm
        mvc.perform(post("/api/v1/chapters/" + list.getFirst().getId() + "/view").header("Authorization", auth));
        comment(auth, book.getId(), "{'content':'Hay quá'}", 201);
        mvc.perform(put("/api/v1/stories/" + book.getId() + "/rating").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"score\":5}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/wallet/missions").header("Authorization", auth))
                .andExpect(jsonPath("$[*].done", everyItem(is(true)))).andExpect(jsonPath("$[0].progress").value(3));

        mvc.perform(post("/api/v1/wallet/missions/READ/claim").header("Authorization", auth))
                .andExpect(jsonPath("$.claimed").value(true)).andExpect(jsonPath("$.coins").value(10)).andExpect(jsonPath("$.balance").value(10));
        mvc.perform(post("/api/v1/wallet/missions/READ/claim").header("Authorization", auth))
                .andExpect(jsonPath("$.claimed").value(false)).andExpect(jsonPath("$.balance").value(10));
        mvc.perform(post("/api/v1/wallet/missions/comment/claim").header("Authorization", auth)).andExpect(jsonPath("$.balance").value(20));
        mvc.perform(post("/api/v1/wallet/missions/RATE/claim").header("Authorization", auth)).andExpect(jsonPath("$.balance").value(30));
        mvc.perform(post("/api/v1/wallet/missions/NOPE/claim").header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", auth).param("type", "MISSION"))
                .andExpect(jsonPath("$", hasSize(3))).andExpect(content().string(containsString("Nhiệm vụ: Đọc 3 chương")));
        mvc.perform(get("/api/v1/wallet/missions")).andExpect(status().isUnauthorized());
    }

    // ---------- GA11 + GM14 ----------
    @Test void giftCodesAreRedeemedOncePerAccountWithinLimits() throws Exception {
        var admin = user("boss").roles("ADMIN");
        mvc.perform(post("/admin/gift-codes").with(admin).with(csrf()).param("code", "tết 2027").param("coins", "100"))
                .andExpect(flash().attribute("formError", containsString("4 đến 30")));
        mvc.perform(post("/admin/gift-codes").with(admin).with(csrf()).param("code", "tet2027").param("coins", "100")
                        .param("maxUses", "1").param("expiresAt", "2099-01-01T10:00").param("note", "Quà Tết"))
                .andExpect(flash().attribute("successMessage", containsString("TET2027")));
        mvc.perform(post("/admin/gift-codes").with(admin).with(csrf()).param("code", "TET2027").param("coins", "5"))
                .andExpect(flash().attribute("formError", containsString("đã có")));
        mvc.perform(post("/admin/gift-codes").with(admin).with(csrf()).param("coins", "20"))
                .andExpect(flash().attribute("successMessage", containsString("YOMII-")));

        String first = register("lucky");
        String second = register("late");
        mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'code':'nope'}"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':' tet2027 '}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coins").value(100)).andExpect(jsonPath("$.balance").value(100));
        mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'code':'TET2027'}"))).andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("đã dùng")));
        mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", second).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'code':'TET2027'}"))).andExpect(status().isGone()).andExpect(jsonPath("$.message", containsString("hết lượt")));
        assertEquals(100, account("lucky").getCoins());

        GiftCode gift = entities.createQuery("select g from GiftCode g where g.code = 'TET2027'", GiftCode.class).getSingleResult();
        mvc.perform(get("/admin/gift-codes").with(admin).param("view", gift.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("lucky")));
        mvc.perform(post("/admin/gift-codes/" + gift.getId() + "/toggle").with(admin).with(csrf()))
                .andExpect(flash().attribute("successMessage", containsString("Đã tắt")));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", first))
                .andExpect(content().string(containsString("Nhận quà thành công")));
        assertTrue(entities.createQuery("select count(a) from AuditLog a where a.targetType = 'Mã quà tặng'", Long.class)
                .getSingleResult() >= 2, "ghi nhật ký thao tác admin");
    }

    @Test void guessingGiftCodesIsSlowedDown() throws Exception {
        String auth = register("guesser");
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content(json("{'code':'WRONG" + i + "'}"))).andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/v1/wallet/gift-codes/redeem").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'code':'WRONG99'}"))).andExpect(status().isTooManyRequests());
    }

    // ---------- GA12 ----------
    @Test void packPromotionAddsBonusCoinsWithinWindow() throws Exception {
        var admin = user("boss").roles("ADMIN");
        mvc.perform(post("/admin/coin-packs").with(admin).with(csrf()).param("name", "Gói Tết").param("price", "50000")
                        .param("sortOrder", "0").param("active", "true").param("bonusPercent", "20"))
                .andExpect(flash().attribute("formError", containsString("ngày kết thúc")));
        mvc.perform(post("/admin/coin-packs").with(admin).with(csrf()).param("name", "Gói Tết").param("price", "50000")
                        .param("sortOrder", "0").param("active", "true").param("bonusPercent", "20")
                        .param("bonusUntil", LocalDateTime.now().plusDays(5).withNano(0).toString()))
                .andExpect(flash().attributeExists("successMessage"));
        String auth = register("promo");
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth))
                .andExpect(jsonPath("$.packs[0].name").value("Gói Tết")).andExpect(jsonPath("$.packs[0].coins").value(60000))
                .andExpect(jsonPath("$.packs[0].baseCoins").value(50000)).andExpect(jsonPath("$.packs[0].bonusPercent").value(20));
        Long pack = entities.createQuery("select p.id from CoinPack p where p.name = 'Gói Tết'", Long.class).getSingleResult();
        mvc.perform(post("/api/v1/wallet/topups").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"packId\":" + pack + "}")).andExpect(status().isOk());
        CoinTransaction txn = entities.createQuery("select t from CoinTransaction t where t.user.username = 'promo'", CoinTransaction.class)
                .getSingleResult();
        assertEquals(60000, txn.getCoins());
        assertEquals("Gói Tết (+20%)", txn.getPackName());

        // Hết hạn khuyến mãi thì về số xu gốc
        CoinPack saved = entities.find(CoinPack.class, pack);
        saved.setBonusUntil(LocalDateTime.now().minusMinutes(1));
        entities.flush();
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth))
                .andExpect(jsonPath("$.packs[0].coins").value(50000)).andExpect(jsonPath("$.packs[0].bonusPercent").value(0));
    }

    // ---------- GM13 ----------
    @Test void unlockWholeStoryAtDiscount() throws Exception {
        Story book = story("Truyện trọn bộ", "Tác giả C");
        chapter(book, 1, false);
        Chapter six = chapter(book, 6, true);
        chapter(book, 7, true);
        chapter(book, 8, true);
        String auth = register("binger");
        giveCoins("binger", 200);
        mvc.perform(post("/api/v1/chapters/" + six.getId() + "/unlock").header("Authorization", auth))
                .andExpect(jsonPath("$.coins").value(150));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/unlock-all").header("Authorization", auth))
                .andExpect(jsonPath("$.chapters").value(2)).andExpect(jsonPath("$.fullPrice").value(100))
                .andExpect(jsonPath("$.discount").value(10)).andExpect(jsonPath("$.price").value(90));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/unlock-all")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/stories/" + book.getId() + "/unlock-all").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":100}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("90 xu")));
        mvc.perform(post("/api/v1/stories/" + book.getId() + "/unlock-all").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":90}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chapters").value(2)).andExpect(jsonPath("$.coins").value(60));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/chapters").header("Authorization", auth))
                .andExpect(jsonPath("$[*].locked", everyItem(is(false))));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/unlock-all").header("Authorization", auth))
                .andExpect(jsonPath("$.chapters").value(0)).andExpect(jsonPath("$.price").value(0));
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", auth).param("type", "UNLOCK"))
                .andExpect(content().string(containsString("Trọn bộ 2 chương")));

        String poor = register("poorbinger");
        mvc.perform(post("/api/v1/stories/" + book.getId() + "/unlock-all").header("Authorization", poor))
                .andExpect(status().isPaymentRequired()).andExpect(jsonPath("$.message", containsString("135 xu")));
    }

    // ---------- GM15 + GM20 + GA14 ----------
    @Test void repliesLikesChapterCommentsAndBannedWords() throws Exception {
        Story book = story("Truyện bình luận", "Tác giả D");
        Chapter one = chapter(book, 1, false);
        String alice = register("alice");
        String bob = register("bob");
        comment(alice, book.getId(), "{'content':'Mở đầu cuốn quá'}", 201);
        Long root = lastCommentId();
        comment(bob, book.getId(), "{'content':'Đồng ý','parentId':" + root + "}", 201);
        Long reply = lastCommentId();
        // Trả lời một câu trả lời thì vẫn gắn vào bình luận gốc
        comment(alice, book.getId(), "{'content':'Cảm ơn','parentId':" + reply + "}", 201);
        comment(bob, book.getId(), "{'content':'Chương 1 hay','chapterId':" + one.getId() + "}", 201);

        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments"))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].replies").value(2));
        mvc.perform(get("/api/v1/comments/" + root + "/replies"))
                .andExpect(jsonPath("$", hasSize(2))).andExpect(jsonPath("$[0].content").value("Đồng ý"))
                .andExpect(jsonPath("$[1].parentId").value(root));
        mvc.perform(get("/api/v1/chapters/" + one.getId() + "/comments"))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].content").value("Chương 1 hay"))
                .andExpect(jsonPath("$[0].chapterId").value(one.getId()));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", alice))
                .andExpect(content().string(containsString("bob đã trả lời bình luận của bạn")));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", bob))
                .andExpect(content().string(not(containsString("alice đã trả lời")))
                ).andExpect(status().isOk());

        mvc.perform(put("/api/v1/comments/" + root + "/like").header("Authorization", bob))
                .andExpect(jsonPath("$.likes").value(1)).andExpect(jsonPath("$.liked").value(true));
        mvc.perform(put("/api/v1/comments/" + root + "/like").header("Authorization", bob)).andExpect(jsonPath("$.likes").value(1));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", bob))
                .andExpect(jsonPath("$[0].likes").value(1)).andExpect(jsonPath("$[0].liked").value(true));
        mvc.perform(delete("/api/v1/comments/" + root + "/like").header("Authorization", bob)).andExpect(jsonPath("$.likes").value(0));
        mvc.perform(put("/api/v1/comments/" + root + "/like")).andExpect(status().isUnauthorized());

        // GA14: từ cấm
        var mod = user("mod").roles("MODERATOR");
        mvc.perform(post("/admin/banned-words").with(mod).with(csrf()).param("word", "Đồ Ngốc\nspam"))
                .andExpect(flash().attribute("successMessage", containsString("2 từ")));
        comment(bob, book.getId(), "{'content':'Tác giả đúng là đồ ngốc!'}", 201);
        Long bad = lastCommentId();
        comment(bob, book.getId(), "{'content':'spammer chính hiệu'}", 201);
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments"))
                .andExpect(jsonPath("$", hasSize(2))).andExpect(content().string(not(containsString("đồ ngốc"))));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments").header("Authorization", bob))
                .andExpect(jsonPath("$[1].pending").value(true)).andExpect(jsonPath("$[1].hidden").value(true));
        mvc.perform(get("/admin/comments").with(mod)).andExpect(model().attribute("flaggedCount", 1L))
                .andExpect(content().string(containsString("Chờ duyệt")));
        mvc.perform(post("/admin/comments/" + bad + "/approve").with(mod).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/api/v1/stories/" + book.getId() + "/comments"))
                .andExpect(content().string(containsString("đồ ngốc")));

        // Xóa hẳn bình luận gốc kéo theo trả lời và lượt thích
        mvc.perform(put("/api/v1/comments/" + reply + "/like").header("Authorization", alice));
        mvc.perform(post("/admin/comments/" + root + "/delete").with(mod).with(csrf()));
        mvc.perform(post("/admin/comments/" + root + "/force").with(mod).with(csrf()));
        entities.flush();
        entities.clear();
        assertNull(entities.find(Comment.class, reply));
        assertEquals(0L, entities.createQuery("select count(l) from CommentLike l", Long.class).getSingleResult());
    }

    // ---------- GM16 ----------
    @Test void exploreFiltersByCategoriesChapterCountAndSorts() throws Exception {
        Category action = new Category();
        action.setName("Hành động");
        action.setStatus(true);
        entities.persist(action);
        Category comedy = new Category();
        comedy.setName("Hài");
        comedy.setStatus(true);
        entities.persist(comedy);
        Story both = story("Đủ hai thể loại", "X");
        both.getCategories().add(action);
        both.getCategories().add(comedy);
        both.setStatus("Hoàn thành");
        Story onlyAction = story("Chỉ hành động", "X");
        onlyAction.getCategories().add(action);
        for (int i = 1; i <= 3; i++) chapter(onlyAction, i, false);
        chapter(both, 1, false);
        entities.flush();

        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString(), comedy.getId().toString()))
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].title").value("Đủ hai thể loại"))
                .andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString()).param("minChapters", "2"))
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].title").value("Chỉ hành động"));
        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString()).param("maxChapters", "1"))
                .andExpect(jsonPath("$.items[0].title").value("Đủ hai thể loại"));
        mvc.perform(get("/api/v1/stories").param("category", action.getId().toString()).param("status", "Hoàn thành"))
                .andExpect(jsonPath("$.items", hasSize(1)));
        // "Đang ra" gồm cả bản ghi cũ ghi trạng thái khác "Đang cập nhật"
        onlyAction.setStatus("Đang ra");
        entities.flush();
        mvc.perform(get("/api/v1/stories").param("category", action.getId().toString()).param("status", "Đang cập nhật"))
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].title").value("Chỉ hành động"));

        String rater = register("rater");
        mvc.perform(put("/api/v1/stories/" + onlyAction.getId() + "/rating").header("Authorization", rater)
                .contentType(MediaType.APPLICATION_JSON).content("{\"score\":5}"));
        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString()).param("sort", "rating"))
                .andExpect(jsonPath("$.items[0].title").value("Chỉ hành động"));
        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString()).param("sort", "rating").param("snapshot", "new"))
                .andExpect(jsonPath("$.items[0].title").value("Chỉ hành động")).andExpect(jsonPath("$.snapshot").isNotEmpty());
        mvc.perform(get("/api/v1/stories").param("categories", action.getId().toString()).param("sort", "updated"))
                .andExpect(jsonPath("$.items", hasSize(2)));
    }

    // ---------- GM17 ----------
    @Test void bookmarksAndReadMarksSyncAcrossDevices() throws Exception {
        Story book = story("Truyện đồng bộ", "Y");
        Chapter one = chapter(book, 1, false);
        Chapter two = chapter(book, 2, false);
        String auth = register("syncer");
        mvc.perform(put("/api/v1/profile/bookmarks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'storyId':" + book.getId() + ",'chapterId':" + one.getId()
                                + ",'marked':true,'note':'đoạn hay','storyTitle':'Truyện đồng bộ','chapterLabel':'Chương 1','changedAt':1000}]}")))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].note").value("đoạn hay"));
        // Máy khác gửi bản cũ hơn thì bị bỏ qua; bản mới hơn (bỏ dấu) thì thắng
        mvc.perform(put("/api/v1/profile/bookmarks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'storyId':" + book.getId() + ",'chapterId':" + one.getId() + ",'marked':false,'changedAt':500}]}")))
                .andExpect(jsonPath("$[0].marked").value(true));
        mvc.perform(put("/api/v1/profile/bookmarks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'storyId':" + book.getId() + ",'chapterId':" + one.getId() + ",'marked':false,'changedAt':2000}]}")))
                .andExpect(jsonPath("$[0].marked").value(false)).andExpect(jsonPath("$[0].changedAt").value(2000));
        mvc.perform(put("/api/v1/profile/bookmarks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$", hasSize(1)));

        mvc.perform(put("/api/v1/profile/read-marks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'storyId':" + book.getId() + ",'chapterIds':[" + one.getId() + ",999999]}")))
                .andExpect(jsonPath("$.chapterIds", contains(one.getId().intValue())));
        mvc.perform(put("/api/v1/profile/read-marks").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'storyId':" + book.getId() + ",'chapterIds':[" + two.getId() + "]}")))
                .andExpect(jsonPath("$.chapterIds", hasSize(2)));
        mvc.perform(get("/api/v1/profile/read-marks").header("Authorization", auth).param("storyId", book.getId().toString()))
                .andExpect(jsonPath("$.chapterIds", hasSize(2)));
        mvc.perform(get("/api/v1/profile/read-marks").param("storyId", book.getId().toString())).andExpect(status().isUnauthorized());
    }

    // ---------- GM18 ----------
    @Test void authorPageFollowAndNewStoryNotice() throws Exception {
        story("Truyện một", "Nguyễn Văn A");
        story("Truyện hai", "nguyễn văn a");
        String fan = register("fan");
        mvc.perform(get("/api/v1/authors").param("name", "NGUYỄN VĂN A"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stories", hasSize(2))).andExpect(jsonPath("$.following").value(false));
        mvc.perform(get("/api/v1/authors").param("name", "Không ai")).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/profile/authors").header("Authorization", fan).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Nguyễn Văn A'}")))
                .andExpect(jsonPath("$.following").value(true)).andExpect(jsonPath("$.followers").value(1));
        mvc.perform(get("/api/v1/authors").param("name", "Nguyễn Văn A").header("Authorization", fan))
                .andExpect(jsonPath("$.following").value(true)).andExpect(jsonPath("$.followers").value(1));
        mvc.perform(get("/api/v1/profile/authors").header("Authorization", fan)).andExpect(jsonPath("$", hasSize(1)));

        Story fresh = new Story();
        fresh.setTitle("Truyện ba");
        fresh.setAuthorName("Nguyễn Văn A");
        fresh.setPublished(true);
        fresh.setAuthorNotified(false);
        fresh = stories.saveAndFlush(fresh);
        authors.storyPublished(fresh);
        authors.storyPublished(fresh);
        entities.flush();
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", fan))
                .andExpect(jsonPath("$.items[?(@.title == 'Truyện mới của Nguyễn Văn A')]", hasSize(1)));
        // Truyện có từ trước (authorNotified null) không báo
        Story old = story("Truyện cũ", "Nguyễn Văn A");
        authors.storyPublished(old);
        entities.flush();
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", fan))
                .andExpect(content().string(not(containsString("Truyện cũ"))));

        mvc.perform(delete("/api/v1/profile/authors").header("Authorization", fan).param("name", "nguyễn văn a"))
                .andExpect(jsonPath("$.following").value(false)).andExpect(jsonPath("$.followers").value(0));
    }

    // ---------- GM19 ----------
    @Test void achievementsCountChaptersAndBadges() throws Exception {
        Story book = story("Truyện thành tích", "Z");
        String auth = register("reader19");
        for (int i = 1; i <= 10; i++) {
            Chapter c = chapter(book, i, false);
            mvc.perform(post("/api/v1/chapters/" + c.getId() + "/view").header("Authorization", auth));
        }
        mvc.perform(get("/api/v1/profile/achievements").header("Authorization", auth))
                .andExpect(jsonPath("$.totalChapters").value(10)).andExpect(jsonPath("$.weekChapters").value(10))
                .andExpect(jsonPath("$.week", hasSize(7))).andExpect(jsonPath("$.streak").value(1))
                .andExpect(jsonPath("$.badges[?(@.key == 'ch10')].earned", contains(true)))
                .andExpect(jsonPath("$.badges[?(@.key == 'ch100')].progress", contains(10)))
                .andExpect(jsonPath("$.badges[?(@.key == 'streak7')].earned", contains(false)));
    }

    // ---------- GA15 ----------
    @Test void statsShowTopEarningStoriesAndChapters() throws Exception {
        Story book = story("Truyện bán chạy", "Tác giả E");
        Chapter early = chapter(book, 6, true);
        String auth = register("buyer15");
        giveCoins("buyer15", 100);
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(get("/admin/stats").with(user("boss").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(model().attribute("unlockCoins", 50L))
                .andExpect(content().string(containsString("Truyện bán chạy")))
                .andExpect(content().string(containsString("Chương 6")));
        mvc.perform(get("/admin/stats").with(user("boss").roles("ADMIN")).param("from", "2020-01-01").param("to", "2020-01-31"))
                .andExpect(model().attribute("unlockCoins", 0L));
    }

    // ---------- GA16 ----------
    @Test void topupComplaintsAreCreditedOrRejected() throws Exception {
        String auth = register("complainer");
        Long pack = entities.createQuery("select p.id from CoinPack p order by p.sortOrder", Long.class).setMaxResults(1).getSingleResult();
        String body = mvc.perform(post("/api/v1/wallet/topups").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"packId\":" + pack + "}")).andReturn().getResponse().getContentAsString();
        var ref = Pattern.compile("\"txnRef\":\"([^\"]+)\"").matcher(body);
        assertTrue(ref.find());
        String txnRef = ref.group(1);

        mvc.perform(post("/api/v1/wallet/complaints").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'txnRef':'" + txnRef + "','message':''}"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/wallet/complaints").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'txnRef':'" + txnRef + "','message':'Đã trừ tiền ngân hàng mà chưa có xu'}")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(post("/api/v1/wallet/complaints").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'txnRef':'" + txnRef + "','message':'Lần nữa'}"))).andExpect(status().isConflict());
        String other = register("stranger");
        mvc.perform(post("/api/v1/wallet/complaints").header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'txnRef':'" + txnRef + "','message':'Của tôi'}"))).andExpect(status().isNotFound());

        var admin = user("boss").roles("ADMIN");
        Long id = entities.createQuery("select c.id from TopupComplaint c where c.username = 'complainer'", Long.class).getSingleResult();
        mvc.perform(get("/admin/complaints").with(admin)).andExpect(status().isOk())
                .andExpect(model().attribute("openCount", 1L)).andExpect(content().string(containsString(txnRef)))
                // Form xử lý phải có CSRF token, thiếu là bấm nút ra trang 403
                .andExpect(content().string(org.hamcrest.Matchers.matchesRegex(
                        "(?s).*<form[^>]*/admin/complaints/\\d+/reject[^>]*>\\s*<input type=\"hidden\" name=\"_csrf\".*")));
        mvc.perform(post("/admin/complaints/" + id + "/resolve").with(admin).with(csrf()).param("reason", ""))
                .andExpect(flash().attribute("formError", containsString("lý do")));
        mvc.perform(post("/admin/complaints/" + id + "/resolve").with(admin).with(csrf()).param("reason", "VNPay đã ghi nhận"))
                .andExpect(flash().attribute("successMessage", containsString("10000 xu")));
        assertEquals(10000, account("complainer").getCoins());
        mvc.perform(post("/admin/complaints/" + id + "/reject").with(admin).with(csrf()).param("reason", "x"))
                .andExpect(flash().attribute("formError", containsString("đã được xử lý")));
        mvc.perform(get("/api/v1/wallet/complaints").header("Authorization", auth))
                .andExpect(jsonPath("$[0].status").value("APPROVED")).andExpect(jsonPath("$[0].reply").value("VNPay đã ghi nhận"));
        mvc.perform(get("/api/v1/wallet/topups/" + txnRef).header("Authorization", auth)).andExpect(jsonPath("$.status").value("SUCCESS"));
        // Đã cộng xu thì không khiếu nại được nữa
        mvc.perform(post("/api/v1/wallet/complaints").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'txnRef':'" + txnRef + "','message':'Lại'}"))).andExpect(status().isConflict());
        mvc.perform(get("/admin/complaints").with(user("ed").roles("EDITOR"))).andExpect(status().isForbidden());
    }
}
