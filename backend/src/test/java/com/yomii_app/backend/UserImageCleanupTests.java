package com.yomii_app.backend;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

// Q11: xóa vĩnh viễn user thì xóa luôn file ảnh đại diện và ảnh bìa
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:user_images;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads-user-images"
})
class UserImageCleanupTests {
    @Autowired UserService service;
    @Autowired UserRepository users;
    @Autowired CommentRepository comments;

    private final Path root = Path.of("target/test-uploads-user-images");

    private Path file(String folder, String name) throws IOException {
        Files.createDirectories(root.resolve(folder));
        return Files.write(root.resolve(folder).resolve(name), new byte[]{1});
    }

    private User user(String username, String avatar, String cover) {
        var user = new User();
        user.setUsername(username);
        user.setPassword("x");
        user.setAvatarImage(avatar);
        user.setCoverImage(cover);
        return users.save(user);
    }

    @Test void permanentlyDeletingAUserRemovesTheirImages() throws Exception {
        String avatarName = UUID.randomUUID() + ".png";
        String coverName = UUID.randomUUID() + ".jpg";
        Path avatar = file("avatars", avatarName);
        Path cover = file("backgrounds", coverName);
        User user = user("anh-user", "/uploads/avatars/" + avatarName, "/uploads/backgrounds/" + coverName);

        service.deleteUser(user.getId());
        assertTrue(Files.exists(avatar), "Vào thùng rác thì vẫn giữ ảnh để còn khôi phục");
        assertTrue(Files.exists(cover));

        service.deleteForceUser(user.getId());
        assertFalse(users.existsById(user.getId()));
        assertFalse(Files.exists(avatar));
        assertFalse(Files.exists(cover));
    }

    @Test void blockedPermanentDeleteKeepsImages() throws Exception {
        String avatarName = UUID.randomUUID() + ".png";
        Path avatar = file("avatars", avatarName);
        User user = user("con-binh-luan", "/uploads/avatars/" + avatarName, null);
        var comment = new Comment();
        comment.setUser(user);
        comment.setContent("Hay");
        comments.save(comment);

        service.deleteUser(user.getId());
        assertThrows(IllegalStateException.class, () -> service.deleteForceUser(user.getId()));
        assertTrue(users.existsById(user.getId()));
        assertTrue(Files.exists(avatar), "Không xóa được user thì không xóa ảnh");
    }

    @Test void userWithoutUploadedImagesStillDeletes() {
        User user = user("khong-anh", null, "https://example.com/ngoai.png");
        service.deleteUser(user.getId());
        assertDoesNotThrow(() -> service.deleteForceUser(user.getId()));
        assertFalse(users.existsById(user.getId()));
    }
}
