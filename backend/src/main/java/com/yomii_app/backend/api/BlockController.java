package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.entity.UserBlock;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// Chặn người dùng: bình luận và trả lời của người bị chặn không hiện với người chặn
@RestController
@RequestMapping("/api/v1")
public class BlockController {
    static final int MAX_BLOCKS = 500;

    private final EntityManager entities;
    private final UserRepository users;
    private final ReadingApiService reading;

    public BlockController(EntityManager entities, UserRepository users, ReadingApiService reading) {
        this.entities = entities;
        this.users = users;
        this.reading = reading;
    }

    public record BlockedUser(String username, String name, String avatar, java.time.LocalDateTime since) {}

    @GetMapping("/profile/blocks")
    @Transactional(readOnly = true)
    public List<BlockedUser> list(Authentication authentication) {
        User me = me(authentication);
        List<Object[]> rows = entities.createQuery("""
                        select u.username, u.lastName, u.firstName, u.avatarImage, b.createAt
                        from UserBlock b, User u where b.blockerId = :me and u.id = b.blockedId
                        order by b.createAt desc""", Object[].class)
                .setParameter("me", me.getId()).getResultList();
        return rows.stream().map(r -> {
            String name = java.util.stream.Stream.of((String) r[1], (String) r[2])
                    .filter(p -> p != null && !p.isBlank()).map(String::strip)
                    .collect(java.util.stream.Collectors.joining(" "));
            return new BlockedUser((String) r[0], name.isEmpty() ? (String) r[0] : name,
                    reading.absoluteUrl((String) r[3]), (java.time.LocalDateTime) r[4]);
        }).toList();
    }

    @PutMapping("/users/{username}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void block(@PathVariable String username, Authentication authentication) {
        User me = me(authentication);
        User target = target(username);
        if (target.getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bạn không thể chặn chính mình.");
        }
        if (target.isStaff()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không chặn được tài khoản quản trị.");
        }
        if (exists(me.getId(), target.getId())) return;
        long count = entities.createQuery("select count(b) from UserBlock b where b.blockerId = :me", Long.class)
                .setParameter("me", me.getId()).getSingleResult();
        if (count >= MAX_BLOCKS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bạn đã chặn tối đa " + MAX_BLOCKS + " người.");
        }
        entities.persist(new UserBlock(me.getId(), target.getId()));
    }

    @DeleteMapping("/users/{username}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void unblock(@PathVariable String username, Authentication authentication) {
        User me = me(authentication);
        User target = target(username);
        entities.createQuery("delete from UserBlock b where b.blockerId = :me and b.blockedId = :them")
                .setParameter("me", me.getId()).setParameter("them", target.getId()).executeUpdate();
    }

    private boolean exists(String me, String them) {
        return entities.createQuery("""
                        select count(b) from UserBlock b where b.blockerId = :me and b.blockedId = :them""", Long.class)
                .setParameter("me", me).setParameter("them", them).getSingleResult() > 0;
    }

    private User me(Authentication authentication) {
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }

    private User target(String username) {
        return users.findByUsernameIgnoreCaseAndDeletedAtIsNull(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng."));
    }
}
