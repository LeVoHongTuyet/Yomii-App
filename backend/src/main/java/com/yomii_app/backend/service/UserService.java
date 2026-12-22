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
