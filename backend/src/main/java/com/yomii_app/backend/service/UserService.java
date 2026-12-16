package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.UserUpdateRequest;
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

    public List<User> getUsers(){
        return userRepository.findByDeletedAtIsNull();
    }

    public User getUser(String id){
        return userRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy dữ liệu đã chọn."));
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
        user.setDeletedAt(LocalDateTime.now());
        userRepository.save(user);
    }
    public List<User> getDeletedUsers() {
        return userRepository.findByDeletedAtIsNotNull();
    }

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

        userRepository.delete(user);
    }

    public void restoreUser(String userId) {
        User user = getUser(userId);

        user.setDeletedAt(null);

        userRepository.save(user);
    }
    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateUser(String password, String firstName,
                             String lastName, java.time.LocalDate dob) {
        if (password != null && !password.isEmpty()
                && (password.isBlank() || password.length() < 6 || password.length() > 100)) {
            throw new IllegalArgumentException("Mật khẩu từ 6 đến 100 ký tự và không được chỉ có khoảng trắng.");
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
