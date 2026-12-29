package com.yomii_app.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// Giao dịch xu (TT4, TT6): nạp qua cổng thanh toán, mở khóa chương, admin cộng/trừ.
// Giữ lại khi xóa tài khoản hoặc chương để còn đối soát (user/chapter về null, còn tên đã lưu).
@Entity
@Table(name = "coin_transaction", indexes = {
        @Index(name = "idx_coin_tx_user", columnList = "user_id"),
        @Index(name = "idx_coin_tx_created", columnList = "create_at"),
        @Index(name = "idx_coin_tx_story", columnList = "story_id, type")})
public class CoinTransaction {
    public static final String TOPUP = "TOPUP";
    public static final String UNLOCK = "UNLOCK";
    public static final String ADJUST = "ADJUST";
    public static final String CHECKIN = "CHECKIN";
    public static final String MISSION = "MISSION";
    public static final String GIFT = "GIFT";
    // GM23: mua gói tháng qua VNPay (coins = 0, vipDays = số ngày)
    public static final String VIP = "VIP";
    // GM24: tặng xu cho truyện (coins âm, storyId)
    public static final String DONATE = "DONATE";
    // Phần xu tác giả nhận khi người đọc ủng hộ hoặc mở khóa chương truyện của họ
    public static final String WRITER = "WRITER";
    // Xu thưởng giải cuộc thi viết
    public static final String CONTEST = "CONTEST";

    public static final String PENDING = "PENDING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String EXPIRED = "EXPIRED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(length = 50)
    private String username;

    @Column(length = 10, nullable = false)
    private String type;

    @Column(length = 10, nullable = false)
    private String status;

    // Số xu thay đổi: dương là cộng, âm là trừ
    @Column(nullable = false)
    private Long coins;

    // Số dư sau giao dịch, chỉ có khi thành công
    private Long balanceAfter;

    // Số tiền (VND) với giao dịch nạp
    private Long amount;

    @Column(length = 60)
    private String packName;

    @Column(length = 40, unique = true)
    private String txnRef;

    @Column(length = 20)
    private String gateway;

    @Column(length = 40)
    private String gatewayRef;

    @Column(length = 20)
    private String bankCode;

    @Column(length = 10)
    private String responseCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chapter_id")
    private Chapter chapter;

    @Column(length = 255)
    private String chapterLabel;

    @Column(length = 255)
    private String note;

    @Column(length = 50)
    private String actor;

    // GM23: số ngày VIP của giao dịch mua gói tháng
    private Integer vipDays;

    // GM24: truyện được tặng xu (không khóa ngoại để giữ lịch sử khi truyện bị xóa)
    @Column(name = "story_id")
    private Long storyId;

    public Integer getVipDays() { return vipDays; }
    public void setVipDays(Integer vipDays) { this.vipDays = vipDays; }
    public Long getStoryId() { return storyId; }
    public void setStoryId(Long storyId) { this.storyId = storyId; }

    // Nơi đưa người dùng về app sau khi trả tiền
    @Column(length = 255)
    private String appReturn;

    @CreationTimestamp
    @Column(name = "create_at")
    private LocalDateTime createAt;

    private LocalDateTime completedAt;

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) {
        this.user = user;
        if (user != null) this.username = user.getUsername();
    }
    public String getUsername() { return username; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getCoins() { return coins; }
    public void setCoins(Long coins) { this.coins = coins; }
    public Long getBalanceAfter() { return balanceAfter; }
    public void setBalanceAfter(Long balanceAfter) { this.balanceAfter = balanceAfter; }
    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }
    public String getPackName() { return packName; }
    public void setPackName(String packName) { this.packName = packName; }
    public String getTxnRef() { return txnRef; }
    public void setTxnRef(String txnRef) { this.txnRef = txnRef; }
    public String getGateway() { return gateway; }
    public void setGateway(String gateway) { this.gateway = gateway; }
    public String getGatewayRef() { return gatewayRef; }
    public void setGatewayRef(String gatewayRef) { this.gatewayRef = gatewayRef; }
    public String getBankCode() { return bankCode; }
    public void setBankCode(String bankCode) { this.bankCode = bankCode; }
    public String getResponseCode() { return responseCode; }
    public void setResponseCode(String responseCode) { this.responseCode = responseCode; }
    public Chapter getChapter() { return chapter; }
    public void setChapter(Chapter chapter) { this.chapter = chapter; }
    public String getChapterLabel() { return chapterLabel; }
    public void setChapterLabel(String chapterLabel) { this.chapterLabel = chapterLabel; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }
    public String getAppReturn() { return appReturn; }
    public void setAppReturn(String appReturn) { this.appReturn = appReturn; }
    public LocalDateTime getCreateAt() { return createAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public String typeName() {
        return switch (type) {
            case TOPUP -> "Nạp xu";
            case UNLOCK -> "Mở khóa chương";
            case CHECKIN -> "Điểm danh";
            case MISSION -> "Nhiệm vụ";
            case GIFT -> "Mã quà tặng";
            case VIP -> "Gói tháng";
            case DONATE -> "Ủng hộ truyện";
            case WRITER -> "Thu nhập tác giả";
            case CONTEST -> "Giải cuộc thi";
            default -> "Điều chỉnh";
        };
    }

    public String statusName() {
        return switch (status) {
            case SUCCESS -> "Thành công";
            case FAILED -> "Thất bại";
            case EXPIRED -> "Hết hạn";
            default -> "Đang chờ";
        };
    }
}
