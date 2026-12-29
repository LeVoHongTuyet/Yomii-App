package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

// Chia xu cho tác giả: người đọc ủng hộ hoặc mở khóa chương truyện do người dùng tự đăng thì tác giả nhận một phần xu
// (tỉ lệ chỉnh ở Cài đặt xu). Chạy trong giao dịch của việc ủng hộ/mở khóa nên lỗi thì cả hai cùng hủy.
@Service
public class WriterShareService {
    private final EntityManager entities;
    private final CoinSettings settings;

    public WriterShareService(EntityManager entities, CoinSettings settings) {
        this.entities = entities;
        this.settings = settings;
    }

    public void fromDonation(Story story, String readerId, long coins) {
        credit(story, readerId, coins, settings.writerShareDonate(), "Ủng hộ");
    }

    public void fromUnlock(Story story, String readerId, long coins, String what) {
        credit(story, readerId, coins, settings.writerShareUnlock(), what);
    }

    private void credit(Story story, String readerId, long coins, int percent, String what) {
        if (story == null || story.getOwnerId() == null || story.getOwnerId().equals(readerId)) return;
        long share = coins * Math.max(0, Math.min(percent, 100)) / 100;
        if (share <= 0) return;
        User owner = entities.find(User.class, story.getOwnerId(), LockModeType.PESSIMISTIC_WRITE);
        if (owner == null || owner.getDeletedAt() != null || owner.isWriterBanned()) return;
        owner.setCoins(owner.getCoins() + share);
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(owner);
        txn.setType(CoinTransaction.WRITER);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins(share);
        txn.setBalanceAfter(owner.getCoins());
        txn.setStoryId(story.getId());
        txn.setChapterLabel(what + " · " + story.getTitle());
        txn.setNote(percent + "% của " + coins + " xu");
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
    }

    public record Earning(String label, long coins, LocalDateTime at) {}
    public record Earnings(long total, long last30Days, int donatePercent, int unlockPercent, List<Earning> recent) {}

    public Earnings earnings(String writerId) {
        long total = sum(writerId, null);
        long month = sum(writerId, LocalDateTime.now().minusDays(30));
        List<Earning> recent = entities.createQuery("""
                        select t from CoinTransaction t where t.user.id = :u and t.type = 'WRITER' and t.status = 'SUCCESS'
                        order by t.id desc""", CoinTransaction.class)
                .setParameter("u", writerId).setMaxResults(30).getResultList().stream()
                .map(t -> new Earning(t.getChapterLabel(), t.getCoins(), t.getCompletedAt())).toList();
        return new Earnings(total, month, settings.writerShareDonate(), settings.writerShareUnlock(), recent);
    }

    private long sum(String writerId, LocalDateTime since) {
        return entities.createQuery("""
                        select coalesce(sum(t.coins), 0) from CoinTransaction t where t.user.id = :u and t.type = 'WRITER'
                          and t.status = 'SUCCESS' and t.completedAt >= :since""", Long.class)
                .setParameter("u", writerId).setParameter("since", since == null ? LocalDateTime.of(2000, 1, 1, 0, 0) : since)
                .getSingleResult();
    }
}
