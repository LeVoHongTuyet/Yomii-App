package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.AccountDtos.Profile;
import com.yomii_app.backend.entity.CoinTopUp;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.entity.UserNotification;
import com.yomii_app.backend.repository.CoinTopUpRepository;
import com.yomii_app.backend.repository.UserNotificationRepository;
import com.yomii_app.backend.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Ví xu: gói nạp, nạp xu (thanh toán giả lập) và thông báo trong app
@RestController
@RequestMapping("/api/v1")
public class WalletApiController {
    public record CoinPackage(String id, int coins, int bonus, int price, String tag) {}

    public static final List<CoinPackage> PACKAGES = List.of(
            new CoinPackage("xu50", 50, 0, 10_000, null),
            new CoinPackage("xu100", 100, 10, 20_000, null),
            new CoinPackage("xu300", 300, 50, 50_000, "Phổ biến"),
            new CoinPackage("xu650", 650, 150, 100_000, null),
            new CoinPackage("xu1400", 1400, 400, 200_000, "Hời nhất"),
            new CoinPackage("xu3600", 3600, 1100, 500_000, null));

    // Tên hiển thị của phương thức thanh toán, cũng là danh sách được chấp nhận
    static final Map<String, String> METHODS = Map.of(
            "bank", "Chuyển khoản ngân hàng", "wallet", "Ví điện tử", "card", "Thẻ ngân hàng");

    public record TopUpRequest(@NotBlank String packageId, @NotBlank String method) {}
    public record Receipt(String code, int coins, int bonus, int price, String method, Instant createdAt) {}
    public record TopUpResult(Profile profile, Receipt receipt) {}
    public record NotificationItem(Long id, String kind, String title, String body, Instant createdAt, boolean read) {}
    public record Notifications(long unread, List<NotificationItem> items) {}
    public record Unread(long unread) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final CoinTopUpRepository topUps;
    private final UserNotificationRepository notifications;

    public WalletApiController(UserRepository users, CoinTopUpRepository topUps,
                               UserNotificationRepository notifications) {
        this.users = users;
        this.topUps = topUps;
        this.notifications = notifications;
    }

    @GetMapping("/coin-packages")
    public List<CoinPackage> packages() {
        return PACKAGES;
    }

    // Chưa nối cổng thanh toán thật: coi như thanh toán thành công ngay, cộng xu và gửi thông báo
    @PostMapping("/profile/coins/top-up")
    @Transactional
    public TopUpResult topUp(@Valid @RequestBody TopUpRequest request, Authentication authentication) {
        CoinPackage pack = PACKAGES.stream().filter(p -> p.id().equals(request.packageId())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gói xu không tồn tại."));
        String method = METHODS.get(request.method());
        if (method == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phương thức thanh toán không hợp lệ.");
        }
        User user = users.findLockedById(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại."));
        int total = pack.coins() + pack.bonus();
        user.setCoins(user.getCoins() + total);
        User saved = users.save(user);

        var topUp = new CoinTopUp();
        topUp.setUser(saved);
        topUp.setCode(newCode());
        topUp.setPackageId(pack.id());
        topUp.setCoins(pack.coins());
        topUp.setBonus(pack.bonus());
        topUp.setPrice(pack.price());
        topUp.setMethod(request.method());
        topUp.setCreatedAt(Instant.now());
        topUps.save(topUp);

        var note = new UserNotification();
        note.setUser(saved);
        note.setKind("TOP_UP");
        note.setTitle("Nạp xu thành công");
        String gift = pack.bonus() > 0 ? " (" + number(pack.coins()) + " xu + " + number(pack.bonus()) + " xu tặng)" : "";
        note.setBody("Bạn đã nhận " + number(total) + " xu" + gift + " qua " + method + ". Số dư hiện tại: "
                + number(saved.getCoins()) + " xu. Mã giao dịch " + topUp.getCode() + ".");
        note.setCreatedAt(topUp.getCreatedAt());
        notifications.save(note);

        return new TopUpResult(Profile.of(saved), new Receipt(topUp.getCode(), pack.coins(), pack.bonus(),
                pack.price(), method, topUp.getCreatedAt()));
    }

    @GetMapping("/profile/notifications")
    public Notifications notifications(Authentication authentication) {
        String id = authentication.getName();
        var items = notifications.findTop50ByUserIdOrderByCreatedAtDescIdDesc(id).stream()
                .map(n -> new NotificationItem(n.getId(), n.getKind(), n.getTitle(), n.getBody(), n.getCreatedAt(),
                        n.getReadAt() != null))
                .toList();
        return new Notifications(notifications.countByUserIdAndReadAtIsNull(id), items);
    }

    @GetMapping("/profile/notifications/unread")
    public Unread unread(Authentication authentication) {
        return new Unread(notifications.countByUserIdAndReadAtIsNull(authentication.getName()));
    }

    @PostMapping("/profile/notifications/read")
    @Transactional
    public Unread markRead(Authentication authentication) {
        notifications.markAllRead(authentication.getName(), Instant.now());
        return new Unread(0);
    }

    private String newCode() {
        String code;
        do {
            byte[] bytes = new byte[4];
            RANDOM.nextBytes(bytes);
            code = "YM" + HexFormat.of().withUpperCase().formatHex(bytes);
        } while (topUps.existsByCode(code));
        return code;
    }

    private static String number(int value) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(value);
    }
}
