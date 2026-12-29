package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Một tin trong hộp thư thông báo của người dùng (GM11): chương mới, bình luận bị ẩn, báo cáo đã xử lý
@Entity
@Table(indexes = @Index(name = "idx_notice_user_created", columnList = "user_id, create_at"))
public class Notice {
    public static final String CHAPTER = "CHAPTER";
    public static final String COMMENT_HIDDEN = "COMMENT_HIDDEN";
    public static final String REPORT = "REPORT";
    // Thông báo admin gửi từ trang Gửi thông báo (GA9)
    public static final String ANNOUNCE = "ANNOUNCE";
    // Nạp xu thành công (TT2)
    public static final String PAYMENT = "PAYMENT";
    // GM15: có người trả lời bình luận; GM18: tác giả đang theo dõi có truyện mới
    public static final String REPLY = "REPLY";
    public static final String AUTHOR = "AUTHOR";
    // Kết quả duyệt truyện/chương người đọc tự đăng
    public static final String WRITER = "WRITER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 30)
    private String kind;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String body;

    // Bấm vào tin thì mở truyện này (có thể trống)
    private Long storyId;

    @CreationTimestamp
    private LocalDateTime createAt;

    private LocalDateTime readAt;

    public static Notice of(User user, String kind, String title, String body, Long storyId) {
        Notice notice = new Notice();
        notice.user = user;
        notice.kind = kind;
        notice.title = title.length() > 200 ? title.substring(0, 200) : title;
        notice.body = body == null || body.length() <= 500 ? body : body.substring(0, 497) + "...";
        notice.storyId = storyId;
        return notice;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getKind() { return kind; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public Long getStoryId() { return storyId; }
    public LocalDateTime getCreateAt() { return createAt; }
    public LocalDateTime getReadAt() { return readAt; }
    public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }
}
