package com.yomii_app.backend.payment;

import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

// Ví xu (TT1), nạp xu qua VNPay (TT2), mở khóa chương đọc sớm (TT3), admin cộng/trừ xu (TT6)
@Service
public class WalletService {
    private static final Logger log = LoggerFactory.getLogger(WalletService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter REF = DateTimeFormatter.ofPattern("yyMMddHHmmss");
    public static final long MAX_ADJUST = 1_000_000;

    public enum Confirm { OK, BAD_SIGNATURE, NOT_FOUND, BAD_AMOUNT, ALREADY }
    // vipUntil: hạn gói tháng sau giao dịch VIP, đọc sẵn trong giao dịch để trang kết quả khỏi chạm quan hệ lười
    public record Confirmation(Confirm result, CoinTransaction txn, LocalDateTime vipUntil) {
        public Confirmation(Confirm result, CoinTransaction txn) {
            this(result, txn, txn != null && CoinTransaction.VIP.equals(txn.getType()) && txn.getUser() != null
                    ? txn.getUser().getVipUntil() : null);
        }
    }

    private final EntityManager entities;
    private final VnpayGateway vnpay;
    private final NoticeService notices;
    private final ReadingApiService reading;
    private final CoinSettings settings;

    public WalletService(EntityManager entities, VnpayGateway vnpay, NoticeService notices, ReadingApiService reading,
                         CoinSettings settings) {
        this.settings = settings;
        this.entities = entities;
        this.vnpay = vnpay;
        this.notices = notices;
        this.reading = reading;
    }

    // Gói mặc định khi chưa có gói nào; admin sửa ở trang Gói xu
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedPacks() {
        long count = entities.createQuery("select count(p) from CoinPack p", Long.class).getSingleResult();
        if (count > 0) return;
        // 1đ = 1 xu
        Object[][] defaults = {{"Gói 10K", 10_000L, 10_000}, {"Gói 20K", 20_000L, 20_000}, {"Gói 50K", 50_000L, 50_000},
                {"Gói 100K", 100_000L, 100_000}, {"Gói 200K", 200_000L, 200_000}};
        int order = 1;
        for (Object[] d : defaults) {
            CoinPack pack = new CoinPack();
            pack.setName((String) d[0]);
            pack.setPrice((Long) d[1]);
            pack.setCoins((Integer) d[2]);
            pack.setSortOrder(order++);
            entities.persist(pack);
        }
    }

    @Transactional(readOnly = true)
    public List<CoinPack> activePacks() {
        return entities.createQuery("select p from CoinPack p where p.active = true order by p.sortOrder, p.price",
                CoinPack.class).getResultList();
    }

    public boolean gatewayReady() {
        return vnpay.configured();
    }

    // ---------- TT2: nạp xu ----------
    public record Checkout(String txnRef, String payUrl) {}

    @Transactional
    public Checkout startTopup(String userId, Long packId, String appReturn, String returnUrl, String clientIp) {
        if (!vnpay.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cổng thanh toán chưa được cấu hình.");
        }
        User user = activeUser(userId, LockModeType.NONE);
        CoinPack pack = packId == null ? null : entities.find(CoinPack.class, packId);
        if (pack == null || !Boolean.TRUE.equals(pack.getActive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gói xu không còn bán. Vui lòng chọn gói khác.");
        }
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.TOPUP);
        txn.setStatus(CoinTransaction.PENDING);
        // Khuyến mãi (GA12) chốt lúc tạo giao dịch
        int bonus = pack.bonusAt(LocalDateTime.now());
        txn.setCoins((long) pack.coinsAt(LocalDateTime.now()));
        txn.setAmount(pack.getPrice());
        txn.setPackName(bonus > 0 ? pack.getName() + " (+" + bonus + "%)" : pack.getName());
        txn.setGateway("VNPAY");
        txn.setTxnRef("YM" + LocalDateTime.now().format(REF) + String.format("%06d", RANDOM.nextInt(1_000_000)));
        txn.setAppReturn(safeAppReturn(appReturn));
        entities.persist(txn);
        entities.flush();
        return new Checkout(txn.getTxnRef(), vnpay.payUrl(txn, returnUrl, clientIp));
    }

    // ---------- GM23: gói tháng VIP ----------
    public record VipOffer(int price, int days, boolean active, LocalDateTime until, boolean canBuy) {}

    @Transactional(readOnly = true)
    public VipOffer vipOffer(String userId) {
        User user = activeUser(userId, LockModeType.NONE);
        return new VipOffer(settings.vipPrice(), settings.vipDays(), user.isVip(), user.getVipUntil(), vnpay.configured());
    }

    @Transactional
    public Checkout startVip(String userId, String appReturn, String returnUrl, String clientIp) {
        if (!vnpay.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cổng thanh toán chưa được cấu hình.");
        }
        User user = activeUser(userId, LockModeType.NONE);
        int days = settings.vipDays();
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.VIP);
        txn.setStatus(CoinTransaction.PENDING);
        txn.setCoins(0L);
        txn.setVipDays(days);
        txn.setAmount((long) settings.vipPrice());
        txn.setPackName("Gói tháng " + days + " ngày");
        txn.setGateway("VNPAY");
        txn.setTxnRef("YV" + LocalDateTime.now().format(REF) + String.format("%06d", RANDOM.nextInt(1_000_000)));
        txn.setAppReturn(safeAppReturn(appReturn));
        entities.persist(txn);
        entities.flush();
        return new Checkout(txn.getTxnRef(), vnpay.payUrl(txn, returnUrl, clientIp));
    }

    static boolean paidType(CoinTransaction txn) {
        return CoinTransaction.TOPUP.equals(txn.getType()) || CoinTransaction.VIP.equals(txn.getType());
    }

    private static final DateTimeFormatter UNTIL = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    // Giao dịch đã trả tiền: cộng xu (nạp xu) hoặc cộng ngày VIP (gói tháng, cộng dồn khi còn hạn).
    // Người gọi đã khóa dòng user. Trả về câu báo cho người dùng.
    public static String grant(CoinTransaction txn, User user, LocalDateTime now) {
        if (CoinTransaction.VIP.equals(txn.getType())) {
            LocalDateTime from = user.getVipUntil() != null && user.getVipUntil().isAfter(now) ? user.getVipUntil() : now;
            int days = txn.getVipDays() == null ? 30 : txn.getVipDays();
            user.setVipUntil(from.plusDays(days));
            txn.setBalanceAfter(user.getCoins());
            return "Gói tháng " + days + " ngày đã kích hoạt, dùng đến " + user.getVipUntil().format(UNTIL) + ".";
        }
        user.setCoins(user.getCoins() + txn.getCoins());
        txn.setBalanceAfter(user.getCoins());
        return "+" + txn.getCoins() + " xu (" + txn.getPackName() + "). Số dư: " + user.getCoins() + " xu.";
    }

    // Chỉ cho quay về app (scheme yomii, hoặc exp khi chạy Expo Go); địa chỉ khác bỏ qua để không thành chuyển hướng mở
    static String safeAppReturn(String url) {
        if (url == null || url.isBlank() || url.length() > 255) return null;
        String value = url.strip();
        return value.matches("(?i)^(yomii|exp|exps)://[^\\s\"'<>]*$") ? value : null;
    }

    // Xác nhận từ VNPay (IPN hoặc trình duyệt quay về). Khóa dòng giao dịch nên gọi trùng không cộng xu hai lần.
    @Transactional
    public Confirmation confirm(Map<String, String> fields) {
        if (!vnpay.verify(fields)) return new Confirmation(Confirm.BAD_SIGNATURE, null);
        String ref = fields.get("vnp_TxnRef");
        if (ref == null || !vnpay.tmnCode().equals(fields.get("vnp_TmnCode"))) return new Confirmation(Confirm.NOT_FOUND, null);
        CoinTransaction txn = entities.createQuery("select t from CoinTransaction t where t.txnRef = :ref", CoinTransaction.class)
                .setParameter("ref", ref).setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultStream().findFirst().orElse(null);
        if (txn == null || !paidType(txn)) return new Confirmation(Confirm.NOT_FOUND, null);
        if (!String.valueOf(txn.getAmount() * 100).equals(fields.get("vnp_Amount"))) {
            return new Confirmation(Confirm.BAD_AMOUNT, txn);
        }
        // Hết hạn bên mình nhưng VNPay vẫn báo đã trả tiền thì vẫn cộng xu
        if (!CoinTransaction.PENDING.equals(txn.getStatus()) && !CoinTransaction.EXPIRED.equals(txn.getStatus())) {
            return new Confirmation(Confirm.ALREADY, txn);
        }
        txn.setGatewayRef(fields.get("vnp_TransactionNo"));
        txn.setBankCode(fields.get("vnp_BankCode"));
        txn.setResponseCode(fields.get("vnp_ResponseCode"));
        boolean paid = "00".equals(fields.get("vnp_ResponseCode")) && "00".equals(fields.get("vnp_TransactionStatus"));
        if (!paid) {
            txn.setStatus(CoinTransaction.FAILED);
            txn.setCompletedAt(LocalDateTime.now());
            return new Confirmation(Confirm.OK, txn);
        }
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCompletedAt(VnpayGateway.payDate(fields.get("vnp_PayDate")));
        User user = txn.getUser();
        if (user != null) {
            entities.lock(user, LockModeType.PESSIMISTIC_WRITE);
            entities.refresh(user);
            String message = grant(txn, user, LocalDateTime.now());
            notices.send(user, Notice.PAYMENT, CoinTransaction.VIP.equals(txn.getType()) ? "Mua gói tháng thành công" : "Nạp xu thành công",
                    message, null);
        } else {
            log.warn("Giao dịch {} đã trả tiền nhưng tài khoản đã bị xóa", txn.getTxnRef());
        }
        return new Confirmation(Confirm.OK, txn);
    }

    // Link quá hạn mà chưa có kết quả thì ghi Hết hạn (VNPay vẫn có thể xác nhận sau đó)
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    @Transactional
    public void expireStale() {
        int expired = entities.createQuery("""
                        update CoinTransaction t set t.status = :expired
                        where t.status = :pending and t.type in :paid and t.createAt < :before""")
                .setParameter("expired", CoinTransaction.EXPIRED).setParameter("pending", CoinTransaction.PENDING)
                .setParameter("paid", List.of(CoinTransaction.TOPUP, CoinTransaction.VIP))
                .setParameter("before", LocalDateTime.now().minusMinutes(vnpay.timeoutMinutes() + 10L))
                .executeUpdate();
        if (expired > 0) log.info("Đã ghi hết hạn {} giao dịch nạp xu", expired);
    }

    // ---------- TT3: mở khóa chương ----------
    public record UnlockResult(Long chapterId, long coins, boolean charged) {}

    @org.springframework.beans.factory.annotation.Autowired
    private WriterShareService shares;

    @Transactional
    public UnlockResult unlock(String userId, Long chapterId) {
        Chapter chapter = reading.visibleChapter(chapterId);
        User user = activeUser(userId, LockModeType.PESSIMISTIC_WRITE);
        if (!chapter.isPaidNow() || reading.unlocked(userId, chapterId)) {
            return new UnlockResult(chapterId, user.getCoins(), false);
        }
        int price = settings.unlockPrice();
        if (user.getCoins() < price) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "Bạn cần " + price + " xu để mở chương này, ví đang có " + user.getCoins() + " xu.");
        }
        user.setCoins(user.getCoins() - price);
        ChapterUnlock unlock = new ChapterUnlock();
        unlock.setUser(user);
        unlock.setChapter(chapter);
        unlock.setCoins(price);
        entities.persist(unlock);
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.UNLOCK);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) -price);
        txn.setBalanceAfter(user.getCoins());
        txn.setChapter(chapter);
        txn.setChapterLabel(chapter.getStory().getTitle() + " · Chương " + chapter.getChapterNumber());
        txn.setStoryId(chapter.getStory().getId());
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        shares.fromUnlock(chapter.getStory(), user.getId(), price, "Mở chương " + chapter.getChapterNumber());
        return new UnlockResult(chapterId, user.getCoins(), true);
    }

    // ---------- GM13: mở khóa trọn bộ ----------
    public record BundleQuote(Long storyId, int chapters, int unitPrice, int fullPrice, int discount, int price) {}
    public record BundleResult(int chapters, int price, long coins) {}

    private List<Chapter> lockedChapters(String userId, Long storyId) {
        reading.visibleStory(storyId);
        // VIP đọc được hết, không còn chương nào phải mua
        if (reading.vip(userId)) return List.of();
        java.util.Set<Long> opened = reading.unlockedChapterIds(userId, storyId);
        return entities.createQuery("""
                        select c from Chapter c where c.story.id = :story and c.deletedAt is null and c.isPublished = true
                        and c.earlyAccess = true and c.freeAt > :now order by c.chapterNumber""", Chapter.class)
                .setParameter("story", storyId).setParameter("now", LocalDateTime.now()).getResultList().stream()
                .filter(c -> c.isPaidNow() && !opened.contains(c.getId())).toList();
    }

    static int bundlePrice(int count, int unit, int discount) {
        long full = (long) count * unit;
        return (int) (full - full * discount / 100);
    }

    @Transactional(readOnly = true)
    public BundleQuote bundleQuote(String userId, Long storyId) {
        int count = lockedChapters(userId, storyId).size();
        int unit = settings.unlockPrice();
        int discount = count >= 2 ? settings.bundleDiscount() : 0;
        return new BundleQuote(storyId, count, unit, count * unit, discount, bundlePrice(count, unit, discount));
    }

    @Transactional
    public BundleResult unlockAll(String userId, Long storyId, Integer expectedPrice) {
        User user = activeUser(userId, LockModeType.PESSIMISTIC_WRITE);
        List<Chapter> locked = lockedChapters(userId, storyId);
        if (locked.isEmpty()) return new BundleResult(0, 0, user.getCoins());
        int unit = settings.unlockPrice();
        int discount = locked.size() >= 2 ? settings.bundleDiscount() : 0;
        int price = bundlePrice(locked.size(), unit, discount);
        // Giá đổi giữa lúc xem và lúc bấm (thêm chương, admin đổi giá) thì báo lại để người đọc xác nhận
        if (expectedPrice != null && expectedPrice != price) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Giá trọn bộ vừa thay đổi thành " + price + " xu. Vui lòng xem lại.");
        }
        if (user.getCoins() < price) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "Bạn cần " + price + " xu để mở trọn bộ, ví đang có " + user.getCoins() + " xu.");
        }
        user.setCoins(user.getCoins() - price);
        int left = price;
        for (int i = 0; i < locked.size(); i++) {
            // Chia đều giá cho từng chương, phần lẻ dồn vào chương cuối
            int share = i == locked.size() - 1 ? left : price / locked.size();
            left -= share;
            ChapterUnlock unlock = new ChapterUnlock();
            unlock.setUser(user);
            unlock.setChapter(locked.get(i));
            unlock.setCoins(share);
            entities.persist(unlock);
        }
        Chapter first = locked.getFirst();
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.UNLOCK);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) -price);
        txn.setBalanceAfter(user.getCoins());
        txn.setChapter(first);
        txn.setChapterLabel(first.getStory().getTitle() + " · Trọn bộ " + locked.size() + " chương"
                + (discount > 0 ? " (-" + discount + "%)" : ""));
        txn.setStoryId(first.getStory().getId());
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        shares.fromUnlock(first.getStory(), user.getId(), price, "Mở trọn bộ");
        return new BundleResult(locked.size(), price, user.getCoins());
    }

    // ---------- TT6: admin cộng/trừ xu ----------
    @Transactional
    public CoinTransaction adjust(String username, Long coins, String reason, String actor) {
        String name = username == null ? "" : username.strip();
        User user = entities.createQuery("select u from User u where lower(u.username) = lower(:name) and u.deletedAt is null",
                User.class).setParameter("name", name).getResultStream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người dùng \"" + name + "\"."));
        if (coins == null || coins == 0 || Math.abs(coins) > MAX_ADJUST) {
            throw new IllegalArgumentException("Số xu phải khác 0 và không quá " + MAX_ADJUST + ".");
        }
        String note = reason == null ? "" : reason.strip();
        if (note.isEmpty()) throw new IllegalArgumentException("Vui lòng ghi lý do cộng/trừ xu.");
        if (note.length() > 255) throw new IllegalArgumentException("Lý do tối đa 255 ký tự.");
        entities.lock(user, LockModeType.PESSIMISTIC_WRITE);
        entities.refresh(user);
        if (user.getCoins() + coins < 0) {
            throw new IllegalArgumentException("Ví của " + user.getUsername() + " chỉ có " + user.getCoins() + " xu, không trừ được "
                    + Math.abs(coins) + " xu.");
        }
        user.setCoins(user.getCoins() + coins);
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.ADJUST);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins(coins);
        txn.setBalanceAfter(user.getCoins());
        txn.setNote(note);
        txn.setActor(actor);
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        notices.send(user, Notice.PAYMENT, coins > 0 ? "Bạn được cộng xu" : "Ví xu bị trừ",
                (coins > 0 ? "+" : "") + coins + " xu. Lý do: " + note + ". Số dư: " + user.getCoins() + " xu.", null);
        return txn;
    }

    private User activeUser(String userId, LockModeType lock) {
        User user = entities.find(User.class, userId, lock);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        return user;
    }
}
