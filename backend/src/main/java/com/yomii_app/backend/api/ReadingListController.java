package com.yomii_app.backend.api;

import com.yomii_app.backend.community.CommentFilter;
import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.entity.ReadingList;
import com.yomii_app.backend.entity.ReadingListItem;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

// GM25: danh sách đọc tự tạo, chia sẻ bằng link /l/{code}
@RestController
@RequestMapping("/api/v1")
public class ReadingListController {
    static final int MAX_LISTS = 30;
    static final int MAX_STORIES = 200;
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    // contains: có truyện storyId (khi hỏi kèm storyId). covers: tối đa 3 ảnh bìa đầu danh sách
    public record ListSummary(Long id, String name, String description, boolean shared, String code, long count,
                              List<String> covers, Boolean contains, LocalDateTime updatedAt) {}
    public record ListDetail(Long id, String name, String description, boolean shared, String code, boolean mine,
                             String owner, List<StoryItem> stories) {}
    public record ListForm(String name, String description, Boolean shared) {}

    private final EntityManager entities;
    private final ReadingApiService reading;
    private final CommentFilter filter;

    public ReadingListController(EntityManager entities, ReadingApiService reading, CommentFilter filter) {
        this.entities = entities;
        this.reading = reading;
        this.filter = filter;
    }

    @GetMapping("/reading-lists")
    @Transactional(readOnly = true)
    public List<ListSummary> mine(Authentication authentication, @RequestParam(required = false) Long storyId) {
        User user = user(authentication);
        List<ReadingList> lists = entities.createQuery("""
                        select l from ReadingList l where l.userId = :user order by coalesce(l.updateAt, l.createAt) desc, l.id desc""",
                        ReadingList.class).setParameter("user", user.getId()).getResultList();
        if (lists.isEmpty()) return List.of();
        List<Long> ids = lists.stream().map(ReadingList::getId).toList();
        Map<Long, List<Story>> stories = new HashMap<>();
        entities.createQuery("""
                        select i from ReadingListItem i join fetch i.story s
                        where i.list.id in :ids and s.deletedAt is null and s.isPublished = true
                        order by i.addedAt desc, i.id desc""", ReadingListItem.class)
                .setParameter("ids", ids).getResultList()
                .forEach(i -> stories.computeIfAbsent(i.getList().getId(), k -> new ArrayList<>()).add(i.getStory()));
        return lists.stream().map(l -> {
            List<Story> items = stories.getOrDefault(l.getId(), List.of());
            return new ListSummary(l.getId(), l.getName(), l.getDescription(), l.isShared(), l.getCode(), items.size(),
                    items.stream().limit(3).map(s -> reading.absoluteUrl(s.getCoverImage())).toList(),
                    storyId == null ? null : items.stream().anyMatch(s -> s.getId().equals(storyId)),
                    l.getUpdateAt() != null ? l.getUpdateAt() : l.getCreateAt());
        }).toList();
    }

    @PostMapping("/reading-lists")
    @Transactional
    public ListSummary create(Authentication authentication, @RequestBody(required = false) ListForm form) {
        User user = user(authentication);
        long count = entities.createQuery("select count(l) from ReadingList l where l.userId = :user", Long.class)
                .setParameter("user", user.getId()).getSingleResult();
        if (count >= MAX_LISTS) throw bad("Mỗi tài khoản tạo tối đa " + MAX_LISTS + " danh sách.");
        ReadingList list = new ReadingList();
        list.setUserId(user.getId());
        apply(list, form, true);
        list.setCode(newCode());
        list.setUpdateAt(LocalDateTime.now());
        entities.persist(list);
        entities.flush();
        return new ListSummary(list.getId(), list.getName(), list.getDescription(), list.isShared(), list.getCode(), 0,
                List.of(), null, list.getUpdateAt());
    }

    @GetMapping("/reading-lists/{id}")
    @Transactional(readOnly = true)
    public ListDetail detail(Authentication authentication, @PathVariable Long id) {
        User user = user(authentication);
        ReadingList list = owned(id, user);
        return detail(list, true, user);
    }

    @PutMapping("/reading-lists/{id}")
    @Transactional
    public ListDetail update(Authentication authentication, @PathVariable Long id, @RequestBody(required = false) ListForm form) {
        User user = user(authentication);
        ReadingList list = owned(id, user);
        apply(list, form, false);
        list.setUpdateAt(LocalDateTime.now());
        return detail(list, true, user);
    }

    @DeleteMapping("/reading-lists/{id}")
    @Transactional
    public void delete(Authentication authentication, @PathVariable Long id) {
        ReadingList list = owned(id, user(authentication));
        entities.createQuery("delete from ReadingListItem i where i.list.id = :id").setParameter("id", list.getId()).executeUpdate();
        entities.createQuery("delete from ReadingList l where l.id = :id").setParameter("id", list.getId()).executeUpdate();
        entities.detach(list);
    }

    @PutMapping("/reading-lists/{id}/stories/{storyId}")
    @Transactional
    public ListSummary add(Authentication authentication, @PathVariable Long id, @PathVariable Long storyId) {
        User user = user(authentication);
        ReadingList list = owned(id, user);
        Story story = reading.visibleStory(storyId);
        boolean exists = !entities.createQuery("""
                        select i.id from ReadingListItem i where i.list.id = :list and i.story.id = :story""", Long.class)
                .setParameter("list", list.getId()).setParameter("story", story.getId()).setMaxResults(1).getResultList().isEmpty();
        if (!exists) {
            long count = entities.createQuery("select count(i) from ReadingListItem i where i.list.id = :list", Long.class)
                    .setParameter("list", list.getId()).getSingleResult();
            if (count >= MAX_STORIES) throw bad("Mỗi danh sách tối đa " + MAX_STORIES + " truyện.");
            entities.persist(new ReadingListItem(list, story));
            list.setUpdateAt(LocalDateTime.now());
            entities.flush();
        }
        return summary(list, storyId);
    }

    @DeleteMapping("/reading-lists/{id}/stories/{storyId}")
    @Transactional
    public ListSummary remove(Authentication authentication, @PathVariable Long id, @PathVariable Long storyId) {
        ReadingList list = owned(id, user(authentication));
        int removed = entities.createQuery("delete from ReadingListItem i where i.list.id = :list and i.story.id = :story")
                .setParameter("list", list.getId()).setParameter("story", storyId).executeUpdate();
        if (removed > 0) list.setUpdateAt(LocalDateTime.now());
        return summary(list, storyId);
    }

    // Xem danh sách người khác chia sẻ: không cần đăng nhập, chỉ khi chủ danh sách bật chia sẻ
    @GetMapping("/reading-lists/shared/{code}")
    @Transactional(readOnly = true)
    public ListDetail shared(@PathVariable String code, Authentication authentication) {
        ReadingList list = sharedList(entities, code);
        if (list == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh sách không tồn tại hoặc đã tắt chia sẻ.");
        String viewer = ReadingApiController.viewer(authentication);
        User owner = entities.find(User.class, list.getUserId());
        return detail(list, list.getUserId().equals(viewer), owner);
    }

    // Dùng chung với trang chia sẻ /l/{code}
    public static ReadingList sharedList(EntityManager entities, String code) {
        if (code == null || !code.matches("[A-Za-z0-9]{6,16}")) return null;
        ReadingList list = entities.createQuery("select l from ReadingList l where l.code = :code", ReadingList.class)
                .setParameter("code", code).getResultStream().findFirst().orElse(null);
        if (list == null || !list.isShared()) return null;
        User owner = entities.find(User.class, list.getUserId());
        return owner == null || owner.getDeletedAt() != null ? null : list;
    }

    public static List<Story> stories(EntityManager entities, Long listId) {
        return entities.createQuery("""
                        select s from ReadingListItem i join i.story s
                        where i.list.id = :id and s.deletedAt is null and s.isPublished = true
                        order by i.addedAt desc, i.id desc""", Story.class)
                .setParameter("id", listId).getResultList();
    }

    public static String ownerName(User owner) {
        if (owner == null) return null;
        String name = java.util.stream.Stream.of(owner.getLastName(), owner.getFirstName())
                .filter(p -> p != null && !p.isBlank()).map(String::strip)
                .collect(java.util.stream.Collectors.joining(" "));
        return name.isEmpty() ? owner.getUsername() : name;
    }

    private ListDetail detail(ReadingList list, boolean mine, User owner) {
        return new ListDetail(list.getId(), list.getName(), list.getDescription(), list.isShared(),
                mine || list.isShared() ? list.getCode() : null, mine, ownerName(owner),
                stories(entities, list.getId()).stream().map(reading::storyItem).toList());
    }

    private ListSummary summary(ReadingList list, Long storyId) {
        List<Story> items = stories(entities, list.getId());
        return new ListSummary(list.getId(), list.getName(), list.getDescription(), list.isShared(), list.getCode(), items.size(),
                items.stream().limit(3).map(s -> reading.absoluteUrl(s.getCoverImage())).toList(),
                storyId == null ? null : items.stream().anyMatch(s -> s.getId().equals(storyId)),
                list.getUpdateAt() != null ? list.getUpdateAt() : list.getCreateAt());
    }

    private void apply(ReadingList list, ListForm form, boolean creating) {
        if (form == null) throw bad("Thiếu thông tin danh sách.");
        if (creating || form.name() != null) {
            String name = form.name() == null ? "" : form.name().strip().replaceAll("\\s+", " ");
            if (name.isEmpty()) throw bad("Vui lòng đặt tên danh sách.");
            if (name.length() > 60) throw bad("Tên danh sách tối đa 60 ký tự.");
            list.setName(name);
        }
        if (form.description() != null) {
            String text = form.description().strip();
            if (text.length() > 300) throw bad("Mô tả tối đa 300 ký tự.");
            list.setDescription(text.isEmpty() ? null : text);
        }
        if (form.shared() != null) list.setShared(form.shared());
        // Danh sách chia sẻ ai cũng xem được: tên và mô tả không được chứa từ cấm (GA14)
        if (list.isShared() && (filter.blocked(list.getName()) || filter.blocked(list.getDescription()))) {
            throw bad("Tên hoặc mô tả có từ ngữ không phù hợp nên chưa chia sẻ được.");
        }
    }

    private String newCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 10; i++) code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            boolean taken = !entities.createQuery("select l.id from ReadingList l where l.code = :code", Long.class)
                    .setParameter("code", code.toString()).setMaxResults(1).getResultList().isEmpty();
            if (!taken) return code.toString();
        }
        throw new IllegalStateException("Không tạo được mã chia sẻ.");
    }

    private ReadingList owned(Long id, User user) {
        ReadingList list = id == null ? null : entities.find(ReadingList.class, id);
        if (list == null || !list.getUserId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy danh sách.");
        }
        return list;
    }

    private User user(Authentication authentication) {
        String viewer = ReadingApiController.viewer(authentication);
        User user = viewer == null ? null : entities.find(User.class, viewer);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        }
        return user;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
