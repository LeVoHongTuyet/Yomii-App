package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.ChapterService;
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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Thanh toán: ví xu (TT1), nạp qua VNPay (TT2), mở khóa chương đọc sớm (TT3), lịch sử (TT4),
// cài đặt đọc sớm (TT5), giao dịch và gói xu ở admin (TT6)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payments;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key=",
        "app.vnpay.tmn-code=TESTCODE",
        "app.vnpay.hash-secret=test-hash-secret"
})
@Transactional
class PaymentTests {
    static final String SECRET = "test-hash-secret";

    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired UserRepository users;
    @Autowired ChapterService chapterService;
    @Autowired com.yomii_app.backend.service.UserService userService;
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

    private Long firstPackId() {
        return entities.createQuery("select p.id from CoinPack p order by p.sortOrder", Long.class).setMaxResults(1).getSingleResult();
    }

    private Map<String, String> topup(String auth, Long packId, String appReturn) throws Exception {
        String body = mvc.perform(post("/api/v1/wallet/topups").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'packId':" + packId + (appReturn == null ? "" : ",'appReturn':'" + appReturn + "'") + "}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var url = Pattern.compile("\"payUrl\":\"([^\"]+)\"").matcher(body);
        assertTrue(url.find());
        Map<String, String> fields = new TreeMap<>();
        for (String pair : url.group(1).substring(url.group(1).indexOf('?') + 1).split("&")) {
            String[] kv = pair.split("=", 2);
            fields.put(URLDecoder.decode(kv[0], StandardCharsets.US_ASCII), URLDecoder.decode(kv[1], StandardCharsets.US_ASCII));
        }
        return fields;
    }

    // VNPay ký lại kết quả: các trường vnp_ sắp xếp, URL-encode, HMAC-SHA512
    static String sign(Map<String, String> fields) throws Exception {
        String data = new TreeMap<>(fields).entrySet().stream()
                .filter(e -> !e.getKey().equals("vnp_SecureHash") && !e.getValue().isEmpty())
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.US_ASCII) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private Map<String, String> vnpayResult(Map<String, String> sent, String responseCode, String amount) throws Exception {
        Map<String, String> back = new TreeMap<>();
        back.put("vnp_TmnCode", sent.get("vnp_TmnCode"));
        back.put("vnp_TxnRef", sent.get("vnp_TxnRef"));
        back.put("vnp_Amount", amount == null ? sent.get("vnp_Amount") : amount);
        back.put("vnp_ResponseCode", responseCode);
        back.put("vnp_TransactionStatus", responseCode);
        back.put("vnp_TransactionNo", "14000001");
        back.put("vnp_BankCode", "NCB");
        back.put("vnp_OrderInfo", sent.get("vnp_OrderInfo"));
        back.put("vnp_PayDate", "20261222100000");
        back.put("vnp_SecureHash", sign(back));
        return back;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder withParams(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, Map<String, String> params) {
        params.forEach(request::param);
        return request;
    }

    private Chapter earlyChapter() {
        Story story = new Story();
        story.setTitle("Truyện đọc sớm");
        story.setType("NOVEL");
        story.setPublished(true);
        story.setDescription("Giới thiệu");
        story = stories.save(story);
        Chapter free = new Chapter();
        free.setStory(story);
        free.setTitle("Mở đầu");
        free.setChapterNumber(1L);
        free.setContent("Nội dung miễn phí");
        free.setPublished(true);
        chapters.save(free);
        Chapter early = new Chapter();
        early.setStory(story);
        early.setTitle("Bí mật");
        early.setChapterNumber(6L);
        early.setContent("Nội dung đọc sớm");
        early.setPublished(true);
        early.setEarlyAccess(true);
        early.setCoinPrice(Chapter.UNLOCK_PRICE);
        early.setFreeAt(LocalDateTime.now().plusDays(3));
        return chapters.saveAndFlush(early);
    }

    @Test void topupThroughVnpayCreditsOnceAndOnlyWhenPaid() throws Exception {
        String auth = register("payer");
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth))
                .andExpect(jsonPath("$.coins").value(0)).andExpect(jsonPath("$.canTopUp").value(true))
                .andExpect(jsonPath("$.packs", hasSize(5))).andExpect(jsonPath("$.packs[2].price").value(50000));
        Long pack = firstPackId();
        Map<String, String> sent = topup(auth, pack, "exp://127.0.0.1:8081/--/wallet/result");
        assertEquals("TESTCODE", sent.get("vnp_TmnCode"));
        assertEquals("1000000", sent.get("vnp_Amount"));
        assertTrue(sent.get("vnp_ReturnUrl").endsWith("/payment/vnpay-return"));
        assertEquals(sign(sent), sent.get("vnp_SecureHash"), "link gửi VNPay có chữ ký đúng");

        Map<String, String> bad = new TreeMap<>(vnpayResult(sent, "00", null));
        bad.put("vnp_SecureHash", "00" + bad.get("vnp_SecureHash").substring(2));
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), bad)).andExpect(jsonPath("$.RspCode").value("97"));
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), vnpayResult(sent, "00", "999900")))
                .andExpect(jsonPath("$.RspCode").value("04"));
        assertEquals(0, account("payer").getCoins());

        Map<String, String> paid = vnpayResult(sent, "00", null);
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), paid)).andExpect(jsonPath("$.RspCode").value("00"));
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), paid)).andExpect(jsonPath("$.RspCode").value("02"));
        // Trình duyệt quay về sau IPN: không cộng lần nữa, có nút về app
        mvc.perform(withParams(get("/payment/vnpay-return"), paid))
                .andExpect(status().isOk())
                .andExpect(model().attribute("appLink", "exp://127.0.0.1:8081/--/wallet/result?txnRef=" + sent.get("vnp_TxnRef") + "&status=SUCCESS"))
                .andExpect(content().string(containsString("Quay lại Yomii")));
        assertEquals(10000, account("payer").getCoins(), "1đ = 1 xu");

        mvc.perform(get("/api/v1/wallet/topups/" + sent.get("vnp_TxnRef")).header("Authorization", auth))
                .andExpect(jsonPath("$.status").value("SUCCESS")).andExpect(jsonPath("$.balanceAfter").value(10000));
        mvc.perform(get("/api/v1/profile/notices").header("Authorization", auth))
                .andExpect(content().string(containsString("Nạp xu thành công")));

        Map<String, String> unknown = new TreeMap<>(paid);
        unknown.put("vnp_TxnRef", "YM-NOT-EXIST");
        unknown.put("vnp_SecureHash", sign(unknown));
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), unknown)).andExpect(jsonPath("$.RspCode").value("01"));
    }

    @Test void cancelledPaymentAddsNothingAndUnsafeReturnIsIgnored() throws Exception {
        String auth = register("canceller");
        Map<String, String> sent = topup(auth, firstPackId(), "https://evil.example.com/steal");
        mvc.perform(withParams(get("/payment/vnpay-return"), vnpayResult(sent, "24", null)))
                .andExpect(status().isOk()).andExpect(view().name("payment/result"))
                .andExpect(content().string(containsString("Thanh toán chưa thành công")))
                .andExpect(model().attributeDoesNotExist("appLink"));
        assertEquals(0, account("canceller").getCoins());
        mvc.perform(get("/api/v1/wallet/transactions").header("Authorization", auth))
                .andExpect(jsonPath("$[0].status").value("FAILED")).andExpect(jsonPath("$[0].type").value("TOPUP"));
        mvc.perform(post("/api/v1/wallet/topups").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"packId\":999999}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/wallet")).andExpect(status().isUnauthorized());
    }

    @Test void earlyChapterStaysLockedUntilPaidOrFree() throws Exception {
        Chapter early = earlyChapter();
        Long storyId = early.getStory().getId();
        String reader = register("reader_rich");
        String other = register("reader_poor");

        mvc.perform(get("/api/v1/chapters/" + early.getId()))
                .andExpect(jsonPath("$.locked").value(true)).andExpect(jsonPath("$.content").value(nullValue()))
                .andExpect(jsonPath("$.price").value(50));
        mvc.perform(get("/api/v1/stories/" + storyId + "/chapters").header("Authorization", reader))
                .andExpect(jsonPath("$[0].locked").value(false)).andExpect(jsonPath("$[1].locked").value(true))
                .andExpect(jsonPath("$[1].price").value(50));
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", reader))
                .andExpect(status().isPaymentRequired()).andExpect(jsonPath("$.message", containsString("50 xu")));

        mvc.perform(post("/admin/transactions/adjust").with(user("boss").roles("ADMIN")).with(csrf())
                        .param("username", "reader_rich").param("coins", "70").param("reason", "Tặng thử"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", reader))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coins").value(20)).andExpect(jsonPath("$.charged").value(true));
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", reader))
                .andExpect(jsonPath("$.coins").value(20)).andExpect(jsonPath("$.charged").value(false));
        mvc.perform(get("/api/v1/chapters/" + early.getId()).header("Authorization", reader))
                .andExpect(jsonPath("$.locked").value(false)).andExpect(jsonPath("$.content").value("Nội dung đọc sớm"));
        mvc.perform(get("/api/v1/chapters/" + early.getId()).header("Authorization", other))
                .andExpect(jsonPath("$.locked").value(true));
        mvc.perform(get("/api/v1/wallet/transactions").param("type", "UNLOCK").header("Authorization", reader))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].coins").value(-50))
                .andExpect(jsonPath("$[0].title", containsString("Chương 6")));

        early = chapters.findById(early.getId()).orElseThrow();
        early.setFreeAt(LocalDateTime.now().minusMinutes(1));
        chapters.saveAndFlush(early);
        mvc.perform(get("/api/v1/chapters/" + early.getId()).header("Authorization", other))
                .andExpect(jsonPath("$.locked").value(false)).andExpect(jsonPath("$.content").value("Nội dung đọc sớm"));
        mvc.perform(post("/api/v1/chapters/" + early.getId() + "/unlock").header("Authorization", other))
                .andExpect(jsonPath("$.charged").value(false));
    }

    @Test void chapterFormValidatesEarlyAccess() {
        Chapter base = earlyChapter();
        ChapterCreationRequest request = new ChapterCreationRequest();
        request.setStoryId(base.getStory().getId());
        request.setTitle("Chương ba");
        request.setChapterNumber(3L);
        request.setContent("Nội dung");
        request.setPublished(true);
        request.setEarlyAccess(true);
        request.setFreeAt(LocalDateTime.now().plusDays(2));
        var firstFive = assertThrows(IllegalArgumentException.class, () -> chapterService.createChapter(request));
        assertTrue(firstFive.getMessage().contains("5 chương đầu"));
        request.setFreeAt(null);
        request.setChapterNumber(7L);
        var missing = assertThrows(IllegalArgumentException.class, () -> chapterService.createChapter(request));
        assertTrue(missing.getMessage().contains("mở miễn phí"));
        request.setFreeAt(LocalDateTime.now().minusDays(1));
        assertThrows(IllegalArgumentException.class, () -> chapterService.createChapter(request));
        request.setFreeAt(LocalDateTime.now().plusDays(2));
        Chapter saved = chapterService.createChapter(request);
        assertTrue(saved.isPaidNow());
        assertEquals(50, saved.getCoinPrice(), "giá mở khóa chung");
        // Dữ liệu cũ lỡ bật đọc sớm cho chương trong 5 chương đầu vẫn được đọc miễn phí
        saved.setChapterNumber(5L);
        assertFalse(saved.isPaidNow());
    }

    @Test void adminManagesPacksTransactionsAndRevenue() throws Exception {
        String auth = register("whale");
        var admin = user("boss").roles("ADMIN");
        mvc.perform(post("/admin/coin-packs").with(admin).with(csrf()).param("name", "Gói rẻ").param("price", "5000"))
                .andExpect(flash().attribute("formError", containsString("10.000đ")));
        mvc.perform(post("/admin/coin-packs").with(admin).with(csrf()).param("name", "Gói Tết").param("price", "30000")
                .param("sortOrder", "0").param("active", "true"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth))
                .andExpect(jsonPath("$.packs[0].name").value("Gói Tết"))
                .andExpect(jsonPath("$.packs[0].coins").value(30000));
        Long tet = entities.createQuery("select p.id from CoinPack p where p.name = 'Gói Tết'", Long.class).getSingleResult();

        Map<String, String> sent = topup(auth, tet, null);
        mvc.perform(withParams(get("/payment/vnpay-return"), vnpayResult(sent, "00", null)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("+30000 xu")));

        mvc.perform(post("/admin/transactions/adjust").with(admin).with(csrf())
                .param("username", "whale").param("coins", "-100000").param("reason", "Thu hồi"))
                .andExpect(flash().attribute("formError", containsString("chỉ có 30000 xu")));
        mvc.perform(post("/admin/transactions/adjust").with(admin).with(csrf())
                .param("username", "whale").param("coins", "-30").param("reason", ""))
                .andExpect(flash().attribute("formError", containsString("lý do")));
        mvc.perform(post("/admin/transactions/adjust").with(admin).with(csrf())
                .param("username", "whale").param("coins", "-30").param("reason", "Hoàn một phần"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(29970, account("whale").getCoins());

        mvc.perform(get("/admin/transactions").with(admin).param("user", "wha").param("type", "TOPUP"))
                .andExpect(status().isOk()).andExpect(model().attribute("revenue", 30000L))
                .andExpect(content().string(containsString(sent.get("vnp_TxnRef"))));
        mvc.perform(get("/admin/transactions").with(user("ed").roles("EDITOR"))).andExpect(status().isForbidden());
        String csv = new String(mvc.perform(get("/admin/export/transactions.csv").with(admin).param("user", "whale"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(csv.contains(sent.get("vnp_TxnRef")));
        assertTrue(csv.contains("Hoàn một phần"));

        var model = mvc.perform(get("/admin/stats").with(admin)).andReturn().getModelAndView().getModel();
        @SuppressWarnings("unchecked")
        var series = (List<com.yomii_app.backend.controller.StatsController.Series>) model.get("series");
        assertEquals(30000, series.stream().filter(s -> s.key().equals("revenue")).findFirst().orElseThrow().total());
        mvc.perform(get("/admin/coin-packs").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Gói Tết")));
        var log = entities.createQuery("select a from AuditLog a order by a.id", AuditLog.class).getResultList();
        assertTrue(log.stream().anyMatch(a -> "Cộng/trừ xu".equals(a.getAction()) && a.getTargetLabel().contains("Hoàn một phần")));
    }

    @Autowired com.yomii_app.backend.payment.CheckInService checkIns;

    // GM10: điểm danh mỗi ngày một lần, chuỗi 7 ngày 10-10-10-20-20-20-50, lỡ một ngày thì tính lại
    @Test void dailyCheckInRewardsStreakOncePerDay() throws Exception {
        String auth = register("daily");
        String id = account("daily").getId();
        mvc.perform(get("/api/v1/wallet/checkin").header("Authorization", auth))
                .andExpect(jsonPath("$.checkedToday").value(false)).andExpect(jsonPath("$.streak").value(0))
                .andExpect(jsonPath("$.reward").value(10)).andExpect(jsonPath("$.week", hasSize(7)))
                .andExpect(jsonPath("$.week[0].today").value(true)).andExpect(jsonPath("$.week[6].coins").value(50));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", auth))
                .andExpect(jsonPath("$.claimed").value(true)).andExpect(jsonPath("$.coins").value(10))
                .andExpect(jsonPath("$.balance").value(10)).andExpect(jsonPath("$.status.checkedToday").value(true))
                .andExpect(jsonPath("$.status.week[0].done").value(true));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", auth))
                .andExpect(jsonPath("$.claimed").value(false)).andExpect(jsonPath("$.balance").value(10));
        mvc.perform(get("/api/v1/wallet/transactions").param("type", "CHECKIN").header("Authorization", auth))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].title").value("Điểm danh hằng ngày"));
        mvc.perform(post("/api/v1/wallet/checkin")).andExpect(status().isUnauthorized());

        // Chuỗi các ngày sau (hôm nay đã là ngày 1)
        java.time.LocalDate day = com.yomii_app.backend.payment.CheckInService.today();
        int[] expected = {10, 10, 20, 20, 20, 50, 10};
        for (int i = 0; i < expected.length; i++) {
            var result = checkIns.checkIn(id, day.plusDays(i + 1));
            assertEquals(expected[i], result.coins(), "ngày " + (i + 2));
        }
        assertEquals(8, checkIns.status(id, day.plusDays(7)).streak());
        assertEquals(10 + 140, account("daily").getCoins());
        // Bỏ một ngày: chuỗi đứt, lần sau là ngày 1
        var gap = checkIns.status(id, day.plusDays(9));
        assertEquals(0, gap.streak());
        assertTrue(gap.week().get(0).today());
        assertEquals(10, checkIns.checkIn(id, day.plusDays(9)).coins());
    }

    @Test void deletingAccountKeepsItsTransactionsForReconciliation() throws Exception {
        register("leaver");
        mvc.perform(post("/admin/transactions/adjust").with(user("boss").roles("ADMIN")).with(csrf())
                .param("username", "leaver").param("coins", "10").param("reason", "Quà"));
        User leaver = account("leaver");
        checkIns.checkIn(leaver.getId(), com.yomii_app.backend.payment.CheckInService.today());
        leaver = account("leaver"); // mỗi bước là một request riêng ngoài thực tế
        userService.deleteUser(leaver.getId());
        userService.deleteForceUser(leaver.getId());
        entities.flush();
        entities.clear();
        var kept = entities.createQuery("select t from CoinTransaction t where t.username = 'leaver'", CoinTransaction.class).getResultList();
        assertEquals(2, kept.size(), "giữ cả giao dịch điều chỉnh và điểm danh");
        assertNull(kept.getFirst().getUser());
    }
}
