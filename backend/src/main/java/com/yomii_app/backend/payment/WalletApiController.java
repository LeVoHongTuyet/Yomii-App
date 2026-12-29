package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinPack;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

// API ví xu cho app: số dư và gói (TT1), nạp (TT2), mở khóa chương (TT3), lịch sử (TT4), IPN của VNPay
@RestController
@RequestMapping("/api/v1")
public class WalletApiController {
    static final Set<String> TYPES = Set.of(CoinTransaction.TOPUP, CoinTransaction.UNLOCK, CoinTransaction.ADJUST,
            CoinTransaction.CHECKIN, CoinTransaction.MISSION, CoinTransaction.GIFT, CoinTransaction.VIP, CoinTransaction.DONATE);

    // coins: số xu nhận nếu nạp bây giờ (đã cộng khuyến mãi); baseCoins: số xu gốc. bonusPercent > 0 thì app hiện nhãn khuyến mãi (GA12)
    public record PackItem(Long id, String name, long price, int coins, int baseCoins, int bonusPercent,
                           java.time.LocalDateTime bonusUntil) {}
    // vip/vipUntil: gói tháng (GM23)
    public record Wallet(long coins, boolean canTopUp, List<PackItem> packs, boolean vip, LocalDateTime vipUntil) {}
    public record TopupRequest(Long packId, String appReturn) {}
    public record TxnItem(Long id, String type, String status, long coins, Long balanceAfter, Long amount,
                          String txnRef, String title, String note, LocalDateTime createdAt, LocalDateTime completedAt,
                          Long storyId, Long chapterId) {}

    private final WalletService wallet;
    private final CheckInService checkIns;
    private final MissionService missions;
    private final GiftCodeService gifts;
    private final ComplaintService complaints;
    private final EntityManager entities;

    public WalletApiController(WalletService wallet, CheckInService checkIns, MissionService missions, GiftCodeService gifts,
                               ComplaintService complaints, EntityManager entities) {
        this.complaints = complaints;
        this.gifts = gifts;
        this.wallet = wallet;
        this.checkIns = checkIns;
        this.missions = missions;
        this.entities = entities;
    }

    // GM12: nhiệm vụ hằng ngày
    @GetMapping("/wallet/missions")
    public List<MissionService.Mission> missions(Authentication authentication) {
        user(authentication);
        return missions.missions(authentication.getName(), CheckInService.today());
    }

    @PostMapping("/wallet/missions/{key}/claim")
    public MissionService.ClaimResult claimMission(Authentication authentication, @PathVariable String key) {
        emailVerify.require(user(authentication));
        return missions.claim(authentication.getName(), key, CheckInService.today());
    }

    // GA16: khiếu nại nạp xu chưa nhận được xu
    public record ComplaintRequest(String txnRef, String message) {}

    @PostMapping("/wallet/complaints")
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintService.ComplaintItem complain(Authentication authentication, @RequestBody(required = false) ComplaintRequest body) {
        user(authentication);
        return complaints.create(authentication.getName(), body == null ? null : body.txnRef(), body == null ? null : body.message());
    }

    @GetMapping("/wallet/complaints")
    public List<ComplaintService.ComplaintItem> myComplaints(Authentication authentication) {
        user(authentication);
        return complaints.mine(authentication.getName());
    }

    // Tài khoản mới chưa xác minh email chưa nhận được xu miễn phí
    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.service.EmailVerifyService emailVerify;

    // GM14: nhập mã quà tặng
    public record RedeemRequest(String code) {}

    @PostMapping("/wallet/gift-codes/redeem")
    public GiftCodeService.Redeemed redeem(Authentication authentication, @RequestBody(required = false) RedeemRequest body) {
        emailVerify.require(user(authentication));
        return gifts.redeem(authentication.getName(), body == null ? null : body.code());
    }

    // GM10: điểm danh nhận xu
    @GetMapping("/wallet/checkin")
    public CheckInService.Status checkInStatus(Authentication authentication) {
        user(authentication);
        return checkIns.status(authentication.getName(), CheckInService.today());
    }

    @PostMapping("/wallet/checkin")
    public CheckInService.Result checkIn(Authentication authentication) {
        emailVerify.require(user(authentication));
        return checkIns.checkIn(authentication.getName(), CheckInService.today());
    }

    @GetMapping("/wallet")
    @Transactional(readOnly = true)
    public Wallet wallet(Authentication authentication) {
        User user = user(authentication);
        return new Wallet(user.getCoins(), wallet.gatewayReady(), wallet.activePacks().stream().map(WalletApiController::pack).toList(),
                user.isVip(), user.getVipUntil());
    }

    // ---------- GM23: gói tháng ----------
    public record VipRequest(String appReturn) {}

    @GetMapping("/wallet/vip")
    public WalletService.VipOffer vip(Authentication authentication) {
        return wallet.vipOffer(authentication.getName());
    }

    @PostMapping("/wallet/vip")
    public WalletService.Checkout buyVip(Authentication authentication, @RequestBody(required = false) VipRequest body,
                                         HttpServletRequest request) {
        String returnUrl = ServletUriComponentsBuilder.fromCurrentContextPath().path("/payment/vnpay-return").toUriString();
        return wallet.startVip(authentication.getName(), body == null ? null : body.appReturn(), returnUrl, request.getRemoteAddr());
    }

    @PostMapping("/wallet/topups")
    public WalletService.Checkout topup(Authentication authentication, @RequestBody TopupRequest body,
                                        HttpServletRequest request) {
        // Trình duyệt trên máy người dùng quay về đúng địa chỉ app đang gọi API
        String returnUrl = ServletUriComponentsBuilder.fromCurrentContextPath().path("/payment/vnpay-return").toUriString();
        return wallet.startTopup(authentication.getName(), body == null ? null : body.packId(),
                body == null ? null : body.appReturn(), returnUrl, request.getRemoteAddr());
    }

    @GetMapping("/wallet/topups/{txnRef}")
    @Transactional(readOnly = true)
    public TxnItem topupStatus(Authentication authentication, @PathVariable String txnRef) {
        return entities.createQuery("select t from CoinTransaction t where t.txnRef = :ref and t.user.id = :user",
                        CoinTransaction.class).setParameter("ref", txnRef).setParameter("user", authentication.getName())
                .getResultStream().findFirst().map(WalletApiController::item)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giao dịch."));
    }

    @GetMapping("/wallet/transactions")
    @Transactional(readOnly = true)
    public List<TxnItem> transactions(Authentication authentication, @RequestParam(required = false) String type) {
        String kind = type == null || type.isBlank() ? null : type.strip().toUpperCase();
        if (kind != null && !TYPES.contains(kind)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại giao dịch không hợp lệ.");
        return entities.createQuery("""
                        select t from CoinTransaction t left join fetch t.chapter c left join fetch c.story
                        where t.user.id = :user and (:type is null or t.type = :type)
                        order by t.createAt desc, t.id desc""", CoinTransaction.class)
                .setParameter("user", authentication.getName()).setParameter("type", kind)
                .setMaxResults(200).getResultList().stream().map(WalletApiController::item).toList();
    }

    // GM13: mở khóa trọn bộ các chương đọc sớm còn khóa của một truyện
    @GetMapping("/stories/{id}/unlock-all")
    public WalletService.BundleQuote bundleQuote(Authentication authentication, @PathVariable Long id) {
        user(authentication);
        return wallet.bundleQuote(authentication.getName(), id);
    }

    public record BundleRequest(Integer price) {}

    @PostMapping("/stories/{id}/unlock-all")
    public WalletService.BundleResult unlockAll(Authentication authentication, @PathVariable Long id,
                                                @RequestBody(required = false) BundleRequest body) {
        user(authentication);
        return wallet.unlockAll(authentication.getName(), id, body == null ? null : body.price());
    }

    @PostMapping("/chapters/{id}/unlock")
    public WalletService.UnlockResult unlock(Authentication authentication, @PathVariable Long id) {
        return wallet.unlock(authentication.getName(), id);
    }

    // IPN: máy chủ VNPay gọi thẳng (cần địa chỉ công khai, cấu hình ở trang merchant). Trả mã theo tài liệu VNPay.
    @GetMapping("/payments/vnpay/ipn")
    public Map<String, String> ipn(@RequestParam Map<String, String> fields) {
        var result = wallet.confirm(fields);
        return switch (result.result()) {
            case OK -> Map.of("RspCode", "00", "Message", "Confirm Success");
            case ALREADY -> Map.of("RspCode", "02", "Message", "Order already confirmed");
            case BAD_AMOUNT -> Map.of("RspCode", "04", "Message", "Invalid amount");
            case NOT_FOUND -> Map.of("RspCode", "01", "Message", "Order not found");
            case BAD_SIGNATURE -> Map.of("RspCode", "97", "Message", "Invalid signature");
        };
    }

    static PackItem pack(CoinPack p) {
        var now = java.time.LocalDateTime.now();
        int bonus = p.bonusAt(now);
        return new PackItem(p.getId(), p.getName(), p.getPrice(), p.coinsAt(now), p.getCoins(), bonus,
                bonus > 0 ? p.getBonusUntil() : null);
    }

    static TxnItem item(CoinTransaction t) {
        String title = switch (t.getType()) {
            case CoinTransaction.TOPUP -> "Nạp xu · " + (t.getPackName() == null ? "VNPay" : t.getPackName());
            case CoinTransaction.UNLOCK -> "Mở khóa " + (t.getChapterLabel() == null ? "chương" : t.getChapterLabel());
            case CoinTransaction.CHECKIN -> "Điểm danh hằng ngày";
            case CoinTransaction.MISSION -> "Nhiệm vụ: " + t.getNote();
            case CoinTransaction.GIFT -> "Mã quà tặng";
            case CoinTransaction.VIP -> "Mua " + (t.getPackName() == null ? "gói tháng" : t.getPackName().toLowerCase());
            case CoinTransaction.DONATE -> "Ủng hộ " + (t.getChapterLabel() == null ? "truyện" : t.getChapterLabel());
            default -> t.getCoins() >= 0 ? "Được cộng xu" : "Bị trừ xu";
        };
        var chapter = t.getChapter();
        return new TxnItem(t.getId(), t.getType(), t.getStatus(), t.getCoins(), t.getBalanceAfter(), t.getAmount(),
                t.getTxnRef(), title, t.getNote(), t.getCreateAt(), t.getCompletedAt(),
                chapter == null ? t.getStoryId() : chapter.getStory().getId(), chapter == null ? null : chapter.getId());
    }

    private User user(Authentication authentication) {
        // GET /stories/** mở công khai nên có thể chưa đăng nhập
        if (authentication == null || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        }
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        return user;
    }
}
