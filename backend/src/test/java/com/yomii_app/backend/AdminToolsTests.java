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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GA19 sự kiện nhân xu, GA20 xuất doanh thu, GA21 cảnh báo bất thường, GA22 lên lịch chương hàng loạt
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admintools;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key=",
        "app.vnpay.tmn-code=TESTCODE",
        "app.vnpay.hash-secret=test-hash-secret"
})
@Transactional
class AdminToolsTests {
    static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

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

    private Chapter chapter(Story story, long number, boolean published, String content) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setContent(content);
        chapter.setPublished(published);
        if (published) chapter.setPublishedAt(LocalDateTime.now().minusDays(1));
        return chapters.saveAndFlush(chapter);
    }

    private CoinTransaction txn(User user, String type, long coins, Long amount) {
        CoinTransaction t = new CoinTransaction();
        t.setUser(user);
        t.setType(type);
        t.setStatus(CoinTransaction.SUCCESS);
        t.setCoins(coins);
        t.setAmount(amount);
        t.setTxnRef("T" + System.nanoTime());
        t.setCompletedAt(LocalDateTime.now());
        entities.persist(t);
        return t;
    }

    @Test
    void coinEventDoublesCheckInAndMissionRewards() throws Exception {
        String token = register("event_reader");
        LocalDateTime now = LocalDateTime.now();

        // Kiểm tra dữ liệu nhập
        mvc.perform(post("/admin/coin-events").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("name", "Sai giờ").param("multiplier", "2")
                        .param("startAt", now.plusHours(2).format(INPUT)).param("endAt", now.plusHours(1).format(INPUT)))
                .andExpect(redirectedUrl("/admin/coin-events"))
                .andExpect(flash().attribute("formError", containsString("sau giờ bắt đầu")));
        mvc.perform(post("/admin/coin-events").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("name", "Quá hệ số").param("multiplier", "9")
                        .param("startAt", now.minusHours(1).format(INPUT)).param("endAt", now.plusHours(1).format(INPUT)))
                .andExpect(flash().attribute("formError", containsString("Hệ số")));
        // Biên tập viên không vào được trang sự kiện
        mvc.perform(get("/admin/coin-events").with(user("editor").roles("EDITOR")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/admin/coin-events").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("name", "Cuối tuần x2").param("multiplier", "2")
                        .param("startAt", now.minusHours(1).format(INPUT)).param("endAt", now.plusHours(5).format(INPUT)))
                .andExpect(flash().attribute("successMessage", containsString("Cuối tuần x2")));
        mvc.perform(get("/admin/coin-events").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đang chạy")));

        // Điểm danh ngày 1 mặc định 10 xu, nay x2 = 20 và app thấy sự kiện
        mvc.perform(get("/api/v1/wallet/checkin").header("Authorization", token))
                .andExpect(jsonPath("$.reward").value(20))
                .andExpect(jsonPath("$.week[6].coins").value(100))
                .andExpect(jsonPath("$.event.multiplier").value(2))
                .andExpect(jsonPath("$.event.name").value("Cuối tuần x2"));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", token))
                .andExpect(jsonPath("$.coins").value(20));
        assertEquals(20L, account("event_reader").getCoins());
        CoinTransaction checkin = entities.createQuery(
                "select t from CoinTransaction t where t.type = 'CHECKIN'", CoinTransaction.class).getSingleResult();
        assertTrue(checkin.getNote().contains("Cuối tuần x2 x2"));

        // Nhiệm vụ cũng x2, kèm mức thường
        mvc.perform(get("/api/v1/wallet/missions").header("Authorization", token))
                .andExpect(jsonPath("$[1].coins").value(20))
                .andExpect(jsonPath("$[1].baseCoins").value(10));

        // Hai sự kiện trùng giờ: lấy hệ số lớn nhất, không cộng dồn
        mvc.perform(post("/admin/coin-events").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("name", "Tết x3").param("multiplier", "3")
                        .param("startAt", now.minusHours(1).format(INPUT)).param("endAt", now.plusHours(2).format(INPUT)))
                .andExpect(flash().attribute("successMessage", containsString("x3")));
        mvc.perform(get("/api/v1/wallet/missions").header("Authorization", token))
                .andExpect(jsonPath("$[1].coins").value(30));

        // Kết thúc sớm cả hai thì về mức thường
        for (CoinEvent event : entities.createQuery("select e from CoinEvent e", CoinEvent.class).getResultList()) {
            mvc.perform(post("/admin/coin-events/" + event.getId() + "/stop").with(user("admin").roles("ADMIN")).with(csrf()))
                    .andExpect(flash().attribute("successMessage", containsString("kết thúc sớm")));
        }
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/v1/wallet/missions").header("Authorization", token))
                .andExpect(jsonPath("$[1].coins").value(10))
                .andExpect(jsonPath("$[1].baseCoins").value(10));
        // Hết sự kiện: ngày đã nhận vẫn hiện đúng 20 xu đã nhận, ngày sau về mức thường
        mvc.perform(get("/api/v1/wallet/checkin").header("Authorization", token))
                .andExpect(jsonPath("$.event").doesNotExist())
                .andExpect(jsonPath("$.reward").value(20))
                .andExpect(jsonPath("$.week[0].coins").value(20))
                .andExpect(jsonPath("$.week[1].coins").value(10));

        // Sự kiện chưa bắt đầu thì hủy là xóa hẳn
        mvc.perform(post("/admin/coin-events").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("name", "Sắp tới").param("multiplier", "2")
                        .param("startAt", now.plusDays(1).format(INPUT)).param("endAt", now.plusDays(2).format(INPUT)))
                .andExpect(flash().attributeExists("successMessage"));
        Long upcoming = entities.createQuery("select e.id from CoinEvent e where e.name = 'Sắp tới'", Long.class).getSingleResult();
        mvc.perform(post("/admin/coin-events/" + upcoming + "/stop").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(flash().attribute("successMessage", containsString("Đã hủy")));
        assertNull(entities.find(CoinEvent.class, upcoming));
    }

    @Test
    void exportsRevenueAndTopupsByDateRange() throws Exception {
        register("rev_reader");
        User reader = account("rev_reader");
        Story hot = story("Truyện ăn khách");
        Story quiet = story("Truyện vắng");
        Chapter paid = chapter(hot, 6, true, "Nội dung");
        ChapterUnlock unlock = new ChapterUnlock();
        unlock.setUser(reader);
        unlock.setChapter(paid);
        unlock.setCoins(50);
        entities.persist(unlock);
        CoinTransaction donate = txn(reader, CoinTransaction.DONATE, -100, null);
        donate.setStoryId(hot.getId());
        CoinTransaction donateQuiet = txn(reader, CoinTransaction.DONATE, -20, null);
        donateQuiet.setStoryId(quiet.getId());
        txn(reader, CoinTransaction.TOPUP, 10000, 10000L).setPackName("Gói 10.000 xu");
        txn(reader, CoinTransaction.VIP, 0, 49000L).setPackName("Gói tháng 30 ngày");
        CoinTransaction failed = txn(reader, CoinTransaction.TOPUP, 20000, 20000L);
        failed.setStatus(CoinTransaction.FAILED);
        entities.flush();

        String today = LocalDate.now().toString();
        var revenue = mvc.perform(get("/admin/export/revenue.csv").with(user("admin").roles("ADMIN"))
                        .param("from", today).param("to", today))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("doanh-thu-truyen")))
                .andReturn().getResponse();
        String csv = new String(revenue.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"));
        String[] lines = csv.split("\r\n");
        assertTrue(lines[1].startsWith("ID,Tên truyện"));
        // Truyện thu nhiều hơn đứng trước: 50 xu mở khóa + 100 xu ủng hộ
        assertTrue(lines[2].contains("Truyện ăn khách,Tác giả,1,50,1,100,150"), lines[2]);
        assertTrue(lines[3].contains("Truyện vắng,Tác giả,0,0,1,20,20"), lines[3]);
        assertTrue(lines[4].contains("Tổng cộng,,1,50,2,120,170"), lines[4]);

        String topups = new String(mvc.perform(get("/admin/export/topups.csv").with(user("admin").roles("ADMIN"))
                        .param("from", today).param("to", today))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(topups.contains("Gói 10.000 xu"));
        assertTrue(topups.contains("Gói tháng 30 ngày"));
        assertTrue(topups.contains("Tổng cộng,2 giao dịch,,,59000,10000"), topups);

        // Khoảng ngày khác thì không có dòng nào
        String old = new String(mvc.perform(get("/admin/export/topups.csv").with(user("admin").roles("ADMIN"))
                        .param("from", "2020-01-01").param("to", "2020-01-31"))
                .andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(old.contains("Tổng cộng,0 giao dịch"));
        // Chỉ admin xuất được; trang Thống kê chỉ hiện nút cho admin
        mvc.perform(get("/admin/export/revenue.csv").with(user("editor").roles("EDITOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/stats").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Xuất doanh thu theo truyện")));
        mvc.perform(get("/admin/stats").with(user("editor").roles("EDITOR")))
                .andExpect(content().string(not(containsString("Xuất doanh thu theo truyện"))));
    }

    @Test
    void dashboardWarnsAboutUnusualActivity() throws Exception {
        register("big_payer");
        register("gift_user");
        User payer = account("big_payer");
        User giftUser = account("gift_user");
        mvc.perform(get("/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(not(containsString("Cảnh báo bất thường"))));

        txn(payer, CoinTransaction.TOPUP, 1_500_000, 1_500_000L);
        txn(payer, CoinTransaction.TOPUP, 1_000_000, 1_000_000L);
        txn(giftUser, CoinTransaction.ADJUST, 2500, null);
        GiftCode gift = new GiftCode();
        gift.setCode("LEAK2027");
        gift.setCoins(10);
        entities.persist(gift);
        entities.persist(new GiftRedemption(gift, payer));
        entities.persist(new GiftRedemption(gift, giftUser));
        entities.flush();

        // Hạ ngưỡng mã quà xuống 2 lượt/giờ
        mvc.perform(post("/admin/coin-settings/alerts").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("alertTopup", "2000000").param("alertFreeCoins", "2000")
                        .param("alertGiftHour", "2").param("alertComplaints", "5"))
                .andExpect(flash().attribute("successMessage", containsString("ngưỡng cảnh báo")));
        assertEquals(2, settings.alertGiftHour());
        mvc.perform(post("/admin/coin-settings/alerts").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("alertTopup", "5").param("alertFreeCoins", "2000")
                        .param("alertGiftHour", "2").param("alertComplaints", "5"))
                .andExpect(flash().attribute("formError", containsString("Mức nạp")));

        mvc.perform(get("/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cảnh báo bất thường (3)")))
                .andExpect(content().string(containsString("big_payer nạp 2.500.000đ hôm nay")))
                .andExpect(content().string(containsString("gift_user nhận 2.500 xu miễn phí hôm nay")))
                .andExpect(content().string(containsString("Mã LEAK2027 được dùng 2 lần trong 1 giờ")));
        // Biên tập viên vẫn vào Dashboard nhưng không thấy cảnh báo tiền xu
        mvc.perform(get("/admin/dashboard").with(user("editor").roles("EDITOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Cảnh báo bất thường"))));
    }

    @Test
    void schedulesManyChaptersAtOnce() throws Exception {
        Story story = story("Truyện lên lịch");
        Chapter c4 = chapter(story, 4, false, "Nội dung 4");
        Chapter c6 = chapter(story, 6, false, "Nội dung 6");
        Chapter c7 = chapter(story, 7, false, "Nội dung 7");
        Chapter c8 = chapter(story, 8, true, "Nội dung 8");
        Chapter empty = chapter(story, 9, false, "");
        Story other = story("Truyện khác");
        Chapter foreign = chapter(other, 6, false, "Nội dung");
        LocalDateTime start = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);

        // Chương của truyện khác thì từ chối cả lô
        mvc.perform(post("/admin/chapters/schedule").with(user("editor").roles("EDITOR")).with(csrf())
                        .param("storyId", story.getId().toString())
                        .param("chapterIds", c6.getId().toString(), foreign.getId().toString())
                        .param("startAt", start.format(INPUT)))
                .andExpect(flash().attribute("formError", containsString("không thuộc truyện")));
        mvc.perform(post("/admin/chapters/schedule").with(user("editor").roles("EDITOR")).with(csrf())
                        .param("storyId", story.getId().toString()).param("startAt", start.format(INPUT)))
                .andExpect(flash().attribute("formError", containsString("Chọn ít nhất")));
        mvc.perform(post("/admin/chapters/schedule").with(user("editor").roles("EDITOR")).with(csrf())
                        .param("storyId", story.getId().toString()).param("chapterIds", c6.getId().toString())
                        .param("startAt", LocalDateTime.now().minusHours(1).format(INPUT)))
                .andExpect(flash().attribute("formError", containsString("sau thời điểm hiện tại")));

        mvc.perform(post("/admin/chapters/schedule").with(user("editor").roles("EDITOR")).with(csrf())
                        .param("storyId", story.getId().toString())
                        .param("chapterIds", c7.getId().toString(), c4.getId().toString(), c6.getId().toString(),
                                c8.getId().toString(), empty.getId().toString())
                        .param("startAt", start.format(INPUT)).param("intervalHours", "24")
                        .param("early", "on").param("freeDays", "7"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=" + story.getId()))
                .andExpect(flash().attribute("successMessage", allOf(
                        containsString("Đã hẹn đăng 3 chương"), containsString("bật đọc sớm 4 chương"),
                        containsString("Không hẹn giờ: chương 8 (đã đăng), chương 9 (chưa có nội dung)."),
                        containsString("Không bật đọc sớm: chương 4 (5 chương đầu luôn miễn phí)."))));
        entities.flush();
        entities.clear();
        // Xếp theo số chương: 4 → ngày 1, 6 → ngày 2, 7 → ngày 3
        assertEquals(start, chapters.findById(c4.getId()).orElseThrow().getScheduledAt());
        Chapter six = chapters.findById(c6.getId()).orElseThrow();
        assertEquals(start.plusHours(24), six.getScheduledAt());
        assertFalse(six.getPublished());
        assertTrue(six.getEarlyAccess());
        assertEquals(start.plusHours(24).plusDays(7), six.getFreeAt());
        assertEquals(start.plusHours(48), chapters.findById(c7.getId()).orElseThrow().getScheduledAt());
        assertFalse(Boolean.TRUE.equals(chapters.findById(c4.getId()).orElseThrow().getEarlyAccess()));
        Chapter eight = chapters.findById(c8.getId()).orElseThrow();
        assertNull(eight.getScheduledAt());
        assertTrue(eight.getEarlyAccess());

        // Chỉ tắt đọc sớm, không đổi lịch
        mvc.perform(post("/admin/chapters/schedule").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("storyId", story.getId().toString())
                        .param("chapterIds", c6.getId().toString(), c7.getId().toString()).param("early", "off"))
                .andExpect(flash().attribute("successMessage", containsString("Tắt đọc sớm 2 chương")));
        entities.flush();
        entities.clear();
        Chapter sixAgain = chapters.findById(c6.getId()).orElseThrow();
        assertFalse(sixAgain.getEarlyAccess());
        assertNull(sixAgain.getFreeAt());
        assertEquals(start.plusHours(24), sixAgain.getScheduledAt());

        // Ghi nhật ký thao tác
        mvc.perform(get("/admin/chapters").param("storyId", story.getId().toString()).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Lên lịch hàng loạt")));
        long logs = entities.createQuery("select count(a) from AuditLog a where a.action = 'Lên lịch hàng loạt'", Long.class)
                .getSingleResult();
        assertEquals(2L, logs);
        // Kiểm duyệt viên không có quyền với chương
        mvc.perform(post("/admin/chapters/schedule").with(user("mod").roles("MODERATOR")).with(csrf())
                        .param("storyId", story.getId().toString()).param("chapterIds", c6.getId().toString())
                        .param("early", "off"))
                .andExpect(status().isForbidden());
    }
}
