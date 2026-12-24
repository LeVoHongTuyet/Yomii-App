package com.yomii_app.backend.community;

import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.NoticeRepository;
import org.springframework.stereotype.Service;

import java.util.Collection;

// Ghi tin vào hộp thư thông báo trong app (GM11)
@Service
public class NoticeService {
    private final NoticeRepository notices;

    public NoticeService(NoticeRepository notices) {
        this.notices = notices;
    }

    public void send(User user, String kind, String title, String body, Long storyId) {
        if (user == null || user.getDeletedAt() != null) return;
        notices.save(Notice.of(user, kind, title, body, storyId));
    }

    public void sendAll(Collection<User> users, String kind, String title, String body, Long storyId) {
        notices.saveAll(users.stream().filter(u -> u.getDeletedAt() == null)
                .map(u -> Notice.of(u, kind, title, body, storyId)).toList());
    }
}
