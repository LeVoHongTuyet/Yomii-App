package com.yomii_app.backend.service;

import com.yomii_app.backend.exception.ResourceNotFoundException;

import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;

@Service
public class UserService {
    @Autowired
    private UserRepository userRepository;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private FileUploadService fileUploadService;

    @Autowired
    private com.yomii_app.backend.repository.PushDeviceRepository pushDeviceRepository;

    @Autowired
    private com.yomii_app.backend.repository.PasswordResetCodeRepository passwordResetCodeRepository;
    @Autowired
    private com.yomii_app.backend.repository.RatingRepository ratingRepository;
    @Autowired
    private com.yomii_app.backend.repository.NoticeRepository noticeRepository;
    @Autowired
    private com.yomii_app.backend.repository.ReportRepository reportRepository;

    public List<User> getUsers(){
        return userRepository.findByDeletedAtIsNull();
    }

    public User getUser(String id){
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dữ liệu đã chọn."));
    }

    public User updateUser(String userId, UserUpdateRequest request){
        validateUser(request.getPassword(), request.getFirstName(), request.getLastName(), request.getDob());
        User user = getUser(userId);

        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            if (request.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                throw new IllegalArgumentException("Mật khẩu tối đa 72 byte UTF-8.");
            }
            user.setPassword(passwordEncoder.encode(request.getPassword()));
        }
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setDob(request.getDob());

        return userRepository.save(user);
    }

    // Phân quyền (GA7). Không tự hạ quyền của mình để luôn còn ít nhất một quản trị viên vào được.
    public User changeRole(String userId, String role, String actor) {
        if (!java.util.Set.of(User.ADMIN, User.EDITOR, User.MODERATOR, User.USER).contains(role)) {
            throw new IllegalArgumentException("Vai trò không hợp lệ.");
        }
        User user = getUser(userId);
        if (user.getUsername().equalsIgnoreCase(actor) && !User.ADMIN.equals(role)) {
            throw new IllegalArgumentException("Bạn không thể tự bỏ quyền quản trị của mình.");
        }
        user.setRole(role);
        return userRepository.save(user);
    }

    // Khóa tài khoản (GA3): days = số ngày, null = khóa vĩnh viễn
    public User lockUser(String userId, Integer days, String reason, String actor) {
        User user = getUser(userId);
        if (user.getDeletedAt() != null) throw new IllegalArgumentException("Người dùng đã nằm trong thùng rác.");
        if (user.getUsername().equalsIgnoreCase(actor)) throw new IllegalArgumentException("Bạn không thể tự khóa tài khoản của mình.");
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập lý do khóa.");
        if (why.length() > 255) throw new IllegalArgumentException("Lý do khóa tối đa 255 ký tự.");
        if (days != null && (days < 1 || days > 3650)) throw new IllegalArgumentException("Thời hạn khóa không hợp lệ.");
        user.setLockedUntil(days == null ? User.PERMANENT : LocalDateTime.now().plusDays(days));
        user.setLockReason(why);
        return userRepository.save(user);
    }

    public User unlockUser(String userId) {
        User user = getUser(userId);
        user.setLockedUntil(null);
        user.setLockReason(null);
        return userRepository.save(user);
    }

    public void deleteUser(String userId){
        User user = getUser(userId);
        if (user.getDeletedAt() != null) {
            return;
        }
        // Bình luận, yêu thích, lịch sử đọc vào thùng rác cùng người dùng (Q5)
        LocalDateTime now = Trash.now();
        user.setDeletedAt(now);
        userRepository.save(user);
        favoriteRepository.saveAll(Trash.moveIn(favoriteRepository.findByUser_Id(userId),
                Favorite::getDeletedAt, Favorite::setDeletedAt, now));
        commentRepository.saveAll(Trash.moveIn(commentRepository.findByUser_Id(userId),
                Comment::getDeletedAt, Comment::setDeletedAt, now));
        readingHistoryRepository.saveAll(Trash.moveIn(readingHistoryRepository.findByUser_Id(userId),
                ReadingHistory::getDeletedAt, ReadingHistory::setDeletedAt, now));
    }
    public List<User> getDeletedUsers() {
        return userRepository.findByDeletedAtIsNotNull();
    }

    @org.springframework.transaction.annotation.Transactional
    public void deleteForceUser(String userId) {
        User user = getUser(userId);

        if (user.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        // Không xóa lan: báo rõ dữ liệu còn tham chiếu (tính cả trong thùng rác)
        List<String> references = new ArrayList<>();
        if (favoriteRepository.existsByUser_Id(userId)) references.add("lượt yêu thích");
        if (commentRepository.existsByUser_Id(userId)) references.add("bình luận");
        if (readingHistoryRepository.existsByUser_Id(userId)) references.add("lịch sử đọc");
        if (!references.isEmpty()) {
            throw new IllegalStateException("Người dùng vẫn còn " + String.join(", ", references)
                    + " (kể cả trong thùng rác). Vui lòng xóa vĩnh viễn các dữ liệu này trước.");
        }

        // Mã thông báo đẩy của máy chỉ để gửi tin cho user này (F11)
        pushDeviceRepository.deleteAll(pushDeviceRepository.findByUser_Id(userId));
        // Mã đặt lại mật khẩu (F9) cũng chỉ thuộc user này
        passwordResetCodeRepository.deleteByUserId(userId);
        // Đánh giá, hộp thư, báo cáo đã gửi (GM2, GM4, GM11)
        ratingRepository.deleteByUserId(userId);
        noticeRepository.deleteByUserId(userId);
        reportRepository.deleteByReporterId(userId);
        // Thanh toán: lượt mở khóa xóa theo tài khoản; giao dịch giữ lại để đối soát (còn tên đăng nhập)
        entityManager.createQuery("delete from ChapterUnlock u where u.user.id = :id").setParameter("id", userId).executeUpdate();
        entityManager.createQuery("delete from CheckIn c where c.user.id = :id").setParameter("id", userId).executeUpdate();
        // Lượt thích bình luận, nhiệm vụ, thống kê đọc, theo dõi tác giả, dấu trang chỉ thuộc user này
        for (String entity : new String[]{"CommentLike", "MissionClaim", "DailyRead", "AuthorFollow", "BookmarkSync", "ReadMark"}) {
            entityManager.createQuery("delete from " + entity + " e where e.userId = :id").setParameter("id", userId).executeUpdate();
        }
        // Danh sách đọc (GM25)
        entityManager.createQuery("delete from ReadingListItem i where i.list.id in (select l.id from ReadingList l where l.userId = :id)").setParameter("id", userId).executeUpdate();
        entityManager.createQuery("delete from ReadingList l where l.userId = :id").setParameter("id", userId).executeUpdate();
        entityManager.createQuery("update CoinTransaction t set t.user = null where t.user.id = :id").setParameter("id", userId).executeUpdate();
        userRepository.delete(user);
        // Ảnh đại diện và ảnh bìa chỉ thuộc user này: xóa file sau khi xóa user thành công (Q11)
        for (String image : new String[]{user.getAvatarImage(), user.getCoverImage()}) {
            if (image != null && image.matches("/uploads/(avatars|backgrounds)/[^/]+")) {
                fileUploadService.deleteImageAfterCommit(image);
            }
        }
    }

    public void restoreUser(String userId) {
        User user = getUser(userId);
        LocalDateTime time = user.getDeletedAt();
        if (time == null) {
            return;
        }
        user.setDeletedAt(null);
        userRepository.save(user);
        // Đưa về những mục bị xóa cùng người dùng; mục của truyện còn trong thùng rác thì chờ truyện được khôi phục
        favoriteRepository.saveAll(Trash.restore(favoriteRepository.findByUser_Id(userId),
                Favorite::getDeletedAt, Favorite::setDeletedAt, time, item -> storyDeletedAt(item.getStory())));
        commentRepository.saveAll(Trash.restore(commentRepository.findByUser_Id(userId),
                Comment::getDeletedAt, Comment::setDeletedAt, time, item -> storyDeletedAt(item.getStory())));
        // Lịch sử của chương còn trong thùng rác thì chờ chương được khôi phục (Q13)
        readingHistoryRepository.saveAll(Trash.restore(readingHistoryRepository.findByUser_Id(userId),
                ReadingHistory::getDeletedAt, ReadingHistory::setDeletedAt, time,
                item -> Trash.heldBy(storyDeletedAt(item.getStory()),
                        item.getChapter() == null ? null : item.getChapter().getDeletedAt())));
    }

    private static LocalDateTime storyDeletedAt(com.yomii_app.backend.entity.Story story) {
        return story == null ? null : story.getDeletedAt();
    }
    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateUser(String password, String firstName,
                             String lastName, java.time.LocalDate dob) {
        if (password != null && !password.isEmpty()
                // Cùng quy tắc với app (đăng ký, đổi mật khẩu): 8–72 ký tự, BCrypt chỉ nhận tối đa 72 byte (Q10)
                && (password.isBlank() || password.length() < 8 || password.length() > 72
                    || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)) {
            throw new IllegalArgumentException("Mật khẩu từ 8 đến 72 ký tự (chữ có dấu tính nhiều hơn 1) và không được chỉ có khoảng trắng.");
        }
        if (firstName != null && firstName.length() > 100) {
            throw new IllegalArgumentException("Tên tối đa 100 ký tự.");
        }
        if (lastName != null && lastName.length() > 100) {
            throw new IllegalArgumentException("Họ tối đa 100 ký tự.");
        }
        if (dob != null && dob.isAfter(java.time.LocalDate.now())) {
            throw new IllegalArgumentException("Ngày sinh không được ở tương lai.");
        }
    }
}
