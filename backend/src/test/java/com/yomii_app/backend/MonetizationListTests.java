package com.yomii_app.backend;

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

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GM23 gói tháng VIP, GM24 tặng xu cho truyện, GM25 danh sách đọc, GM27 huy hiệu cạnh tên
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:monetization;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key=",
        "app.vnpay.tmn-code=TESTCODE",
        "app.vnpay.hash-secret=test-hash-secret"
})
@Transactional
class MonetizationListTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired UserRepository users;
    @Autowired EntityManager entities;
    @Autowired CoinSettings settings;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        settings.clearCache();
    }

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

    private Story story(String title) {
        Story story = new Story();
        story.setTitle(title);
        story.setType("NOVEL");
        story.setPublished(true);
        story.setStatus("Đang cập nhật");
        story.setAuthorName("Tác giả");
        story.setDescription("Giới thiệu");
        return stories.saveAndFlush(story);
    }

    private Chapter early(Story story, long number) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setContent("Nội dung " + number);
        chapter.setPublished(true);
        chapter.setEarlyAccess(true);
        chapter.setCoinPrice(50);
        chapter.setFreeAt(LocalDateTime.now().plusDays(3));
        return chapters.saveAndFlush(chapter);
    }

    private static Map<String, String> query(String body) {
        var url = Pattern.compile("\"payUrl\":\"([^\"]+)\"").matcher(body);
        assertTrue(url.find());
        Map<String, String> fields = new TreeMap<>();
        for (String pair : url.group(1).substring(url.group(1).indexOf('?') + 1).split("&")) {
            String[] kv = pair.split("=", 2);
            fields.put(URLDecoder.decode(kv[0], StandardCharsets.US_ASCII), URLDecoder.decode(kv[1], StandardCharsets.US_ASCII));
        }
        return fields;
    }

    private Map<String, String> paid(Map<String, String> sent) throws Exception {
        Map<String, String> back = new TreeMap<>();
        back.put("vnp_TmnCode", sent.get("vnp_TmnCode"));
        back.put("vnp_TxnRef", sent.get("vnp_TxnRef"));
        back.put("vnp_Amount", sent.get("vnp_Amount"));
        back.put("vnp_ResponseCode", "00");
        back.put("vnp_TransactionStatus", "00");
        back.put("vnp_TransactionNo", "14000099");
        back.put("vnp_BankCode", "NCB");
        back.put("vnp_OrderInfo", sent.get("vnp_OrderInfo"));
        back.put("vnp_PayDate", "20261225100000");
        back.put("vnp_SecureHash", PaymentTests.sign(back));
        return back;
    }

    private void ipn(Map<String, String> params, String code) throws Exception {
        var request = get("/api/v1/payments/vnpay/ipn");
        params.forEach(request::param);
        mvc.perform(request).andExpect(jsonPath("$.RspCode").value(code));
    }

    // ---------- GM23 ----------
    @Test void vipPlanBoughtThroughVnpayUnlocksEarlyChaptersAndStacks() throws Exception {
        String auth = register("vipper");
        Story story = story("Truyện VIP");
        Chapter chapter = early(story, 6);
        mvc.perform(get("/api/v1/chapters/" + chapter.getId()).header("Authorization", auth))
                .andExpect(jsonPath("$.locked").value(true)).andExpect(jsonPath("$.content").doesNotExist());
        mvc.perform(get("/api/v1/wallet/vip").header("Authorization", auth))
                .andExpect(jsonPath("$.price").value(49000)).andExpect(jsonPath("$.days").value(30))
                .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.canBuy").value(true));

        String body = mvc.perform(post("/api/v1/wallet/vip").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, String> sent = query(body);
        assertEquals("4900000", sent.get("vnp_Amount"));
        assertTrue(sent.get("vnp_TxnRef").startsWith("YV"));
        // Chưa trả thì chưa có VIP
        mvc.perform(get("/api/v1/chapters/" + chapter.getId()).header("Authorization", auth))
                .andExpect(jsonPath("$.locked").value(true));

        Map<String, String> back = paid(sent);
        ipn(back, "00");
        ipn(back, "02");
        User user = account("vipper");
        assertTrue(user.isVip());
        assertEquals(0, user.getCoins(), "gói tháng không cộng xu");
        LocalDateTime first = user.getVipUntil();
        assertTrue(first.isAfter(LocalDateTime.now().plusDays(29)) && first.isBefore(LocalDateTime.now().plusDays(31)));

        mvc.perform(get("/api/v1/chapters/" + chapter.getId()).header("Authorization", auth))
                .andExpect(jsonPath("$.locked").value(false)).andExpect(jsonPath("$.content").value("Nội dung 6"));
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/chapters").header("Authorization", auth))
                .andExpect(jsonPath("$[0].locked").value(false));
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth))
                .andExpect(jsonPath("$.vip").value(true)).andExpect(jsonPath("$.vipUntil").exists());
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", auth))
                .andExpect(content().string(containsString("Mua gói tháng 30 ngày")));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", auth))
                .andExpect(content().string(containsString("Mua gói tháng thành công")));
        // Trang kết quả nói rõ là gói tháng
        var result = get("/payment/vnpay-return");
        back.forEach(result::param);
        mvc.perform(result).andExpect(content().string(containsString("Mua gói tháng thành công")))
                .andExpect(content().string(containsString("Đọc mọi chương đọc sớm miễn phí đến")));

        // Mua thêm khi còn hạn: cộng dồn
        Map<String, String> second = query(mvc.perform(post("/api/v1/wallet/vip").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getContentAsString());
        ipn(paid(second), "00");
        assertEquals(first.plusDays(30), account("vipper").getVipUntil());

        // Hết hạn thì khóa lại
        User expired = account("vipper");
        expired.setVipUntil(LocalDateTime.now().minusMinutes(1));
        users.saveAndFlush(expired);
        mvc.perform(get("/api/v1/chapters/" + chapter.getId()).header("Authorization", auth))
                .andExpect(jsonPath("$.locked").value(true));
    }

    @Test void adminSetsVipPriceAndRevenueCountsVip() throws Exception {
        mvc.perform(post("/admin/coin-settings").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("unlockPrice", "50").param("bundleDiscount", "10")
                        .param("checkinRewards", "10,10,10,20,20,20,50")
                        .param("missionReadTarget", "3").param("missionRead", "10")
                        .param("missionComment", "10").param("missionRate", "10")
                        .param("vipPrice", "59000").param("vipDays", "31"))
                .andExpect(status().is3xxRedirection());
        settings.clearCache();
        assertEquals(59000, settings.vipPrice());
        assertEquals(31, settings.vipDays());
        mvc.perform(get("/admin/coin-settings").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Gói tháng (VIP)")))
                .andExpect(content().string(containsString("value=\"59000\"")));
        mvc.perform(post("/admin/coin-settings").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("unlockPrice", "50").param("bundleDiscount", "10")
                        .param("checkinRewards", "10,10,10,20,20,20,50")
                        .param("missionReadTarget", "3").param("missionRead", "10")
                        .param("missionComment", "10").param("missionRate", "10")
                        .param("vipPrice", "500").param("vipDays", "31"))
                .andExpect(flash().attributeExists("formError"));

        String auth = register("vipadmin");
        Map<String, String> sent = query(mvc.perform(post("/api/v1/wallet/vip").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getContentAsString());
        assertEquals("5900000", sent.get("vnp_Amount"));
        ipn(paid(sent), "00");
        mvc.perform(get("/admin/transactions").param("type", "VIP").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Gói tháng 31 ngày")))
                .andExpect(content().string(containsString("59.000đ")));
    }

    // ---------- GM24 ----------
    @Test void donationsMoveCoinsAndRankSupporters() throws Exception {
        String a = register("fan_a");
        String b = register("fan_b");
        giveCoins("fan_a", 500);
        giveCoins("fan_b", 300);
        Story story = story("Truyện được ủng hộ");

        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':100,'message':'Cố lên tác giả'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(400)).andExpect(jsonPath("$.storyTotal").value(100));
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':200}")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':150}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.storyTotal").value(450));
        // Thiếu xu, số xu sai, chưa đăng nhập
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':500}")))
                .andExpect(status().isPaymentRequired());
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':5}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/donations")
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'coins':50}")))
                .andExpect(status().isUnauthorized());
        assertEquals(250, account("fan_a").getCoins());
        assertEquals(100, account("fan_b").getCoins());

        // Bảng ủng hộ xem công khai; fan_a 250 xu đứng đầu
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/supporters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCoins").value(450)).andExpect(jsonPath("$.supporters").value(2))
                .andExpect(jsonPath("$.top[0].username").value("fan_a")).andExpect(jsonPath("$.top[0].coins").value(250))
                .andExpect(jsonPath("$.top[1].username").value("fan_b")).andExpect(jsonPath("$.mine").value(0));
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/supporters").header("Authorization", b))
                .andExpect(jsonPath("$.mine").value(200));
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", a))
                .andExpect(content().string(containsString("Ủng hộ Truyện được ủng hộ")));
        // Admin thấy truyện được ủng hộ nhiều nhất
        mvc.perform(get("/admin/stats").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Truyện được ủng hộ nhiều nhất")))
                .andExpect(content().string(containsString("Truyện được ủng hộ")));
    }

    // ---------- GM25 ----------
    @Test void readingListsAreOwnedAndSharedByCode() throws Exception {
        String owner = register("lister");
        String other = register("peeker");
        Story sad = story("Truyện buồn một");
        Story weekend = story("Đọc cuối tuần");

        String created = mvc.perform(post("/api/v1/reading-lists").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'  Truyện   buồn ','description':'Khóc cả đêm'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Truyện buồn"))
                .andExpect(jsonPath("$.shared").value(false)).andReturn().getResponse().getContentAsString();
        var idMatch = Pattern.compile("\"id\":(\\d+)").matcher(created);
        assertTrue(idMatch.find());
        String id = idMatch.group(1);
        var codeMatch = Pattern.compile("\"code\":\"([A-Za-z0-9]+)\"").matcher(created);
        assertTrue(codeMatch.find());
        String code = codeMatch.group(1);

        mvc.perform(put("/api/v1/reading-lists/" + id + "/stories/" + sad.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.contains").value(true));
        mvc.perform(put("/api/v1/reading-lists/" + id + "/stories/" + sad.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(put("/api/v1/reading-lists/" + id + "/stories/" + weekend.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.count").value(2));
        mvc.perform(get("/api/v1/reading-lists").param("storyId", String.valueOf(weekend.getId())).header("Authorization", owner))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].contains").value(true))
                .andExpect(jsonPath("$[0].count").value(2));
        mvc.perform(get("/api/v1/reading-lists/" + id).header("Authorization", owner))
                .andExpect(jsonPath("$.stories", hasSize(2))).andExpect(jsonPath("$.mine").value(true));

        // Người khác không sửa, không xem được khi chưa chia sẻ
        mvc.perform(get("/api/v1/reading-lists/" + id).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/reading-lists/" + id + "/stories/" + sad.getId()).header("Authorization", other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/reading-lists/shared/" + code)).andExpect(status().isNotFound());
        mvc.perform(get("/l/" + code)).andExpect(status().isNotFound());

        mvc.perform(put("/api/v1/reading-lists/" + id).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'shared':true}")))
                .andExpect(jsonPath("$.shared").value(true)).andExpect(jsonPath("$.code").value(code));
        mvc.perform(get("/api/v1/reading-lists/shared/" + code))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Truyện buồn"))
                .andExpect(jsonPath("$.owner").value("lister")).andExpect(jsonPath("$.mine").value(false))
                .andExpect(jsonPath("$.stories", hasSize(2)));
        mvc.perform(get("/l/" + code))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Truyện buồn một")))
                .andExpect(content().string(containsString("yomii://reading-list/" + code)));

        // Truyện bị ẩn thì không hiện trong danh sách
        Story hidden = stories.findById(weekend.getId()).orElseThrow();
        hidden.setPublished(false);
        stories.saveAndFlush(hidden);
        mvc.perform(get("/api/v1/reading-lists/shared/" + code)).andExpect(jsonPath("$.stories", hasSize(1)));

        mvc.perform(delete("/api/v1/reading-lists/" + id + "/stories/" + sad.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.contains").value(false));
        mvc.perform(post("/api/v1/reading-lists").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'name':'   '}")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/reading-lists/" + id).header("Authorization", owner)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reading-lists").header("Authorization", owner)).andExpect(jsonPath("$", hasSize(0)));
    }

    // ---------- GM27 ----------
    @Test void commentsCarryBadgeAndVipFlag() throws Exception {
        String auth = register("badger");
        Story story = story("Truyện bình luận");
        User user = account("badger");
        for (int i = 0; i < 10; i++) {
            Chapter chapter = new Chapter();
            chapter.setStory(story);
            chapter.setTitle("C" + i);
            chapter.setChapterNumber((long) i + 1);
            chapter.setContent("x");
            chapter.setPublished(true);
            chapter = chapters.saveAndFlush(chapter);
            entities.persist(new DailyRead(user.getId(), com.yomii_app.backend.payment.CheckInService.today().minusDays(i),
                    chapter.getId(), story.getId()));
        }
        user.setVipUntil(LocalDateTime.now().plusDays(5));
        users.saveAndFlush(user);
        mvc.perform(post("/api/v1/stories/" + story.getId() + "/comments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'content':'Hay quá'}")))
                .andExpect(status().is2xxSuccessful());
        // 10 chương, 10 ngày liên tiếp: tự hiện huy hiệu khó nhất là "Một tuần bền bỉ"
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments"))
                .andExpect(jsonPath("$[0].badge").value("streak7"))
                .andExpect(jsonPath("$[0].badgeTitle").value("Một tuần bền bỉ"))
                .andExpect(jsonPath("$[0].vip").value(true));

        mvc.perform(put("/api/v1/profile/featured-badge").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'key':'ch10'}")))
                .andExpect(jsonPath("$.featured").value("ch10")).andExpect(jsonPath("$.shown").value("ch10"));
        mvc.perform(get("/api/v1/stories/" + story.getId() + "/comments"))
                .andExpect(jsonPath("$[0].badge").value("ch10")).andExpect(jsonPath("$[0].badgeTitle").value("Khởi động"));
        mvc.perform(put("/api/v1/profile/featured-badge").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'key':'ch500'}")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/profile/featured-badge").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'key':''}")))
                .andExpect(jsonPath("$.featured").doesNotExist()).andExpect(jsonPath("$.shown").value("streak7"));
        mvc.perform(get("/api/v1/profile/achievements").header("Authorization", auth))
                .andExpect(jsonPath("$.streak").value(10)).andExpect(jsonPath("$.bestStreak").value(10));
    }
}
