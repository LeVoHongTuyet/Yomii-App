package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Dọn dữ liệu cũ (Q5): người dùng vào thùng rác trước khi có xóa kéo theo vẫn còn bình luận,
// yêu thích, lịch sử đọc đang hiện. Chạy mỗi lần khởi động; lần đầu chuyển các mục đó vào thùng rác
// cùng mốc xóa của người dùng (để khôi phục người dùng là quay về), các lần sau không còn gì để đổi.
@Component
public class TrashedUserCleanup implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TrashedUserCleanup.class);

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CommentRepository commentRepository;
    @Autowired
    private FavoriteRepository favoriteRepository;
    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Override
    public void run(ApplicationArguments args) {
        int moved = cleanUp();
        if (moved > 0) {
            log.info("Đã chuyển {} bình luận, lượt yêu thích, lịch sử đọc của người dùng trong thùng rác vào thùng rác", moved);
        }
    }

    // Trả về số mục đã chuyển vào thùng rác
    @Transactional
    public int cleanUp() {
        int moved = 0;
        for (User user : userRepository.findByDeletedAtIsNotNull()) {
            var time = user.getDeletedAt();
            var favorites = Trash.moveIn(favoriteRepository.findByUser_Id(user.getId()),
                    Favorite::getDeletedAt, Favorite::setDeletedAt, time);
            var comments = Trash.moveIn(commentRepository.findByUser_Id(user.getId()),
                    Comment::getDeletedAt, Comment::setDeletedAt, time);
            var histories = Trash.moveIn(readingHistoryRepository.findByUser_Id(user.getId()),
                    ReadingHistory::getDeletedAt, ReadingHistory::setDeletedAt, time);
            favoriteRepository.saveAll(favorites);
            commentRepository.saveAll(comments);
            readingHistoryRepository.saveAll(histories);
            moved += favorites.size() + comments.size() + histories.size();
        }
        return moved;
    }
}
