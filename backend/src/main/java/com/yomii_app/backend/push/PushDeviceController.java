package com.yomii_app.backend.push;

import com.yomii_app.backend.entity.PushDevice;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.PushDeviceRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

// Thông báo chương mới (F11): máy đăng ký/hủy nhận thông báo đẩy, và hỏi chương mới của truyện yêu thích.
@RestController
@RequestMapping("/api/v1/profile")
public class PushDeviceController {
    public record Device(@NotBlank @Pattern(regexp = "^Expo(nent)?PushToken\\[[A-Za-z0-9_\\-]{1,180}]$",
            message = "Mã thiết bị không hợp lệ.") String token) {}

    private final EntityManager entities;
    private final PushDeviceRepository devices;
    private final NewChapterService newChapters;

    public PushDeviceController(EntityManager entities, PushDeviceRepository devices, NewChapterService newChapters) {
        this.entities = entities;
        this.devices = devices;
        this.newChapters = newChapters;
    }

    @PutMapping("/push-devices")
    @Transactional
    public ResponseEntity<Void> register(Authentication authentication, @Valid @RequestBody Device body) {
        User user = user(authentication);
        PushDevice device = devices.findByToken(body.token()).orElseGet(PushDevice::new);
        device.setToken(body.token());
        device.setUser(user);
        device.setUpdatedAt(LocalDateTime.now());
        devices.save(device);
        return ResponseEntity.noContent().build();
    }

    // Tắt thông báo hoặc đăng xuất: chỉ xóa mã đang thuộc tài khoản này
    @DeleteMapping("/push-devices")
    @Transactional
    public ResponseEntity<Void> unregister(Authentication authentication, @Valid @RequestBody Device body) {
        User user = user(authentication);
        devices.findByToken(body.token())
                .filter(device -> device.getUser().getId().equals(user.getId()))
                .ifPresent(devices::delete);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/new-chapters")
    public List<NewChapterService.NewChapter> newChapters(Authentication authentication,
                                                          @RequestParam(defaultValue = "0") long since) {
        return newChapters.newChaptersFor(user(authentication).getId(), since);
    }

    private User user(Authentication authentication) {
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }
}
