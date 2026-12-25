package com.yomii_app.backend.payment;

import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.GiftCode;
import com.yomii_app.backend.entity.GiftRedemption;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// GA11 tạo mã quà tặng, GM14 người dùng nhập mã nhận xu
@Service
public class GiftCodeService {
    static final int MAX_WRONG = 10;
    static final Duration WRONG_WINDOW = Duration.ofMinutes(15);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EntityManager entities;
    private final NoticeService notices;
    // Nhập sai nhiều lần liền thì tạm chặn để không dò mã
    private final Map<String, Wrong> wrong = new ConcurrentHashMap<>();

    private record Wrong(int count, Instant since) {}

    public GiftCodeService(EntityManager entities, NoticeService notices) {
        this.entities = entities;
        this.notices = notices;
    }

    public record Redeemed(String code, int coins, long balance) {}

    static String normalize(String code) {
        return code == null ? "" : code.strip().toUpperCase().replaceAll("\\s+", "");
    }

    @Transactional
    public Redeemed redeem(String userId, String rawCode) {
        String code = normalize(rawCode);
        Wrong w = wrong.get(userId);
        if (w != null && w.count() >= MAX_WRONG && w.since().plus(WRONG_WINDOW).isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Bạn nhập sai mã quá nhiều lần. Vui lòng thử lại sau 15 phút.");
        }
        if (code.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập mã quà tặng.");
        GiftCode gift = entities.createQuery("select g from GiftCode g where g.code = :code", GiftCode.class)
                .setParameter("code", code).setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultStream().findFirst().orElse(null);
        if (gift == null || !Boolean.TRUE.equals(gift.getActive())) {
            wrong.merge(userId, new Wrong(1, Instant.now()), (old, one) ->
                    old.since().plus(WRONG_WINDOW).isAfter(Instant.now()) ? new Wrong(old.count() + 1, old.since()) : one);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Mã quà tặng không đúng hoặc đã ngừng.");
        }
        wrong.remove(userId);
        if (gift.isExpired()) throw new ResponseStatusException(HttpStatus.GONE, "Mã quà tặng đã hết hạn.");
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        long used = entities.createQuery("""
                        select count(r) from GiftRedemption r where r.giftCode.id = :code and r.userId = :user""", Long.class)
                .setParameter("code", gift.getId()).setParameter("user", userId).getSingleResult();
        if (used > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Bạn đã dùng mã này rồi.");
        if (gift.isUsedUp()) throw new ResponseStatusException(HttpStatus.GONE, "Mã quà tặng đã hết lượt dùng.");
        gift.setUsedCount(gift.getUsedCount() + 1);
        entities.persist(new GiftRedemption(gift, user));
        user.setCoins(user.getCoins() + gift.getCoins());
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.GIFT);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) gift.getCoins());
        txn.setBalanceAfter(user.getCoins());
        txn.setNote("Mã " + gift.getCode());
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        notices.send(user, Notice.PAYMENT, "Nhận quà thành công",
                "+" + gift.getCoins() + " xu từ mã " + gift.getCode() + ". Số dư: " + user.getCoins() + " xu.", null);
        return new Redeemed(gift.getCode(), gift.getCoins(), user.getCoins());
    }

    // ---------- Admin ----------
    @Transactional(readOnly = true)
    public List<GiftCode> list() {
        return entities.createQuery("select g from GiftCode g order by g.createAt desc, g.id desc", GiftCode.class).getResultList();
    }

    @Transactional(readOnly = true)
    public List<GiftRedemption> redemptions(Long codeId) {
        return entities.createQuery("""
                        select r from GiftRedemption r where r.giftCode.id = :id order by r.createAt desc""", GiftRedemption.class)
                .setParameter("id", codeId).setMaxResults(500).getResultList();
    }

    @Transactional(readOnly = true)
    public GiftCode find(Long id) {
        return entities.find(GiftCode.class, id);
    }

    @Transactional
    public GiftCode create(String rawCode, Integer coins, Integer maxUses, LocalDateTime expiresAt, String note, String actor) {
        String code = normalize(rawCode);
        if (code.isEmpty()) code = randomCode();
        if (!code.matches("[A-Z0-9_-]{4,30}")) {
            throw new IllegalArgumentException("Mã từ 4 đến 30 ký tự, chỉ gồm chữ không dấu, số, gạch ngang hoặc gạch dưới.");
        }
        if (coins == null || coins < 1 || coins > 1_000_000) throw new IllegalArgumentException("Số xu từ 1 đến 1.000.000.");
        if (maxUses != null && (maxUses < 1 || maxUses > 1_000_000)) {
            throw new IllegalArgumentException("Số lượt dùng từ 1 đến 1.000.000, để trống nếu không giới hạn.");
        }
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Hạn dùng phải sau thời điểm hiện tại.");
        }
        String cleanNote = note == null ? null : note.strip();
        if (cleanNote != null && cleanNote.length() > 120) throw new IllegalArgumentException("Ghi chú tối đa 120 ký tự.");
        long exists = entities.createQuery("select count(g) from GiftCode g where g.code = :code", Long.class)
                .setParameter("code", code).getSingleResult();
        if (exists > 0) throw new IllegalArgumentException("Mã \"" + code + "\" đã có.");
        GiftCode gift = new GiftCode();
        gift.setCode(code);
        gift.setCoins(coins);
        gift.setMaxUses(maxUses);
        gift.setExpiresAt(expiresAt);
        gift.setNote(cleanNote == null || cleanNote.isEmpty() ? null : cleanNote);
        gift.setCreatedBy(actor);
        entities.persist(gift);
        return gift;
    }

    @Transactional
    public GiftCode toggle(Long id) {
        GiftCode gift = entities.find(GiftCode.class, id);
        if (gift == null) throw new IllegalArgumentException("Không tìm thấy mã quà tặng.");
        gift.setActive(!Boolean.TRUE.equals(gift.getActive()));
        return gift;
    }

    static String randomCode() {
        StringBuilder code = new StringBuilder("YOMII-");
        for (int i = 0; i < 6; i++) code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return code.toString();
    }
}
