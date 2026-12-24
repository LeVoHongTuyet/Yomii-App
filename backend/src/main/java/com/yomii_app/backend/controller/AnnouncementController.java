package com.yomii_app.backend.controller;

import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.Announcement;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.PushDevice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.push.PushMessage;
import com.yomii_app.backend.push.PushSender;
import com.yomii_app.backend.repository.AnnouncementRepository;
import com.yomii_app.backend.repository.PushDeviceRepository;
import com.yomii_app.backend.service.StoryService;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Gửi thông báo (GA9): tới toàn bộ người dùng hoặc người theo dõi một truyện.
// Ghi vào hộp thư trong app (GM11) và gửi thông báo đẩy tới máy đã bật (F11).
@Controller
public class AnnouncementController {
    private static final Logger log = LoggerFactory.getLogger(AnnouncementController.class);
    static final int TITLE_MAX = 100;
    static final int BODY_MAX = 300;

    private final AnnouncementRepository announcements;
    private final StoryService stories;
    private final NoticeService notices;
    private final PushDeviceRepository devices;
    private final PushSender sender;
    private final EntityManager entities;

    public AnnouncementController(AnnouncementRepository announcements, StoryService stories, NoticeService notices,
                                  PushDeviceRepository devices, PushSender sender, EntityManager entities) {
        this.announcements = announcements;
        this.stories = stories;
        this.notices = notices;
        this.devices = devices;
        this.sender = sender;
        this.entities = entities;
    }

    @GetMapping({"/admin/announcements", "/admin/announcements.html"})
    public String page(Model model) {
        model.addAttribute("history", announcements.findTop50ByOrderByCreateAtDescIdDesc());
        model.addAttribute("stories", stories.getStories().stream()
                .filter(s -> Boolean.TRUE.equals(s.getPublished())).toList());
        model.addAttribute("userCount", entities.createQuery(
                "select count(u) from User u where u.deletedAt is null", Long.class).getSingleResult());
        model.addAttribute("titleMax", TITLE_MAX);
        model.addAttribute("bodyMax", BODY_MAX);
        return "admin/announcements";
    }

    @PostMapping("/admin/announcements")
    @Transactional
    public String send(@RequestParam(defaultValue = "all") String audience, @RequestParam(required = false) Long storyId,
                       @RequestParam(required = false) String title, @RequestParam(required = false) String body,
                       java.security.Principal principal, RedirectAttributes redirect) {
        String heading = title == null ? "" : title.strip();
        String text = body == null ? "" : body.strip();
        try {
            if (heading.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập tiêu đề.");
            if (heading.length() > TITLE_MAX) throw new IllegalArgumentException("Tiêu đề tối đa " + TITLE_MAX + " ký tự.");
            if (text.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập nội dung.");
            if (text.length() > BODY_MAX) throw new IllegalArgumentException("Nội dung tối đa " + BODY_MAX + " ký tự.");
            Story story = null;
            if ("story".equals(audience)) {
                if (storyId == null) throw new IllegalArgumentException("Vui lòng chọn truyện.");
                story = stories.getStory(storyId);
                if (story.getDeletedAt() != null || !Boolean.TRUE.equals(story.getPublished())) {
                    throw new IllegalArgumentException("Truyện chưa đăng hoặc đã nằm trong thùng rác.");
                }
            } else if (!"all".equals(audience)) {
                throw new IllegalArgumentException("Người nhận không hợp lệ.");
            }

            List<User> users = story == null
                    ? entities.createQuery("select u from User u where u.deletedAt is null", User.class).getResultList()
                    : entities.createQuery("select f.user from Favorite f where f.story.id = :id and f.deletedAt is null "
                    + "and f.user.deletedAt is null", User.class).setParameter("id", story.getId()).getResultList();
            Long linkId = story == null ? null : story.getId();
            notices.sendAll(users, Notice.ANNOUNCE, heading, text, linkId);

            List<PushDevice> targets = story == null
                    ? devices.findAll().stream().filter(d -> d.getUser() != null && d.getUser().getDeletedAt() == null).toList()
                    : devices.findFollowersOf(story.getId());
            Map<String, Object> data = new HashMap<>();
            data.put("kind", Notice.ANNOUNCE);
            if (linkId != null) data.put("storyId", linkId);
            int pushed = 0;
            if (!targets.isEmpty()) {
                try {
                    Set<String> gone = sender.send(targets.stream()
                            .map(d -> new PushMessage(d.getToken(), heading, text, data)).toList());
                    if (!gone.isEmpty()) devices.deleteByTokenIn(gone);
                    pushed = targets.size() - gone.size();
                } catch (RuntimeException e) {
                    // Hộp thư vẫn có tin; chỉ thông báo đẩy không đi được
                    log.warn("Không gửi được thông báo đẩy: {}", e.getMessage());
                }
            }

            Announcement sent = new Announcement();
            sent.setTitle(heading);
            sent.setBody(text);
            sent.setStory(story);
            sent.setRecipients(users.size());
            sent.setPushed(pushed);
            sent.setSentBy(principal == null ? null : principal.getName());
            announcements.save(sent);
            redirect.addFlashAttribute("successMessage", "Đã gửi tới " + users.size() + " người"
                    + (pushed > 0 ? ", " + pushed + " máy nhận thông báo đẩy." : "."));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
            redirect.addFlashAttribute("draftTitle", heading);
            redirect.addFlashAttribute("draftBody", text);
        }
        return "redirect:/admin/announcements";
    }
}
