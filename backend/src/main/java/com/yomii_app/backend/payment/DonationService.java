package com.yomii_app.backend.payment;

import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.community.CommentFilter;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// GM24: người đọc tặng xu ủng hộ truyện mình thích; trang truyện có bảng người ủng hộ nhiều nhất
@Service
public class DonationService {
    // Mức gợi ý trên app; người đọc vẫn nhập được số khác trong khoảng MIN..MAX
    public static final List<Integer> AMOUNTS = List.of(50, 100, 200, 500, 1000);
    public static final int MIN = 10;
    public static final int MAX = 100_000;
    public static final int MESSAGE_MAX = 100;

    public record Donated(Long storyId, int coins, long balance, long storyTotal) {}
    public record Supporter(int rank, String username, String name, String avatar, long coins) {}
    public record Supporters(long totalCoins, long supporters, List<Supporter> top, List<Integer> amounts, long mine) {}

    private final EntityManager entities;
    private final ReadingApiService reading;
    private final CommentFilter filter;

    public DonationService(EntityManager entities, ReadingApiService reading, CommentFilter filter) {
        this.entities = entities;
        this.reading = reading;
        this.filter = filter;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private WriterShareService shares;

    @Transactional
    public Donated donate(String userId, Long storyId, Integer coins, String message) {
        Story story = reading.visibleStory(storyId);
        if (coins == null || coins < MIN || coins > MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số xu ủng hộ từ " + MIN + " đến " + MAX + ".");
        }
        String note = message == null ? "" : message.strip().replaceAll("\\s+", " ");
        if (note.length() > MESSAGE_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lời nhắn tối đa " + MESSAGE_MAX + " ký tự.");
        }
        if (!note.isEmpty() && filter.blocked(note)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lời nhắn có từ ngữ không phù hợp, vui lòng sửa lại.");
        }
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        if (user.getCoins() < coins) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "Bạn cần " + coins + " xu để ủng hộ, ví đang có " + user.getCoins() + " xu.");
        }
        user.setCoins(user.getCoins() - coins);
        CoinTransaction txn = new CoinTransaction();
        txn.setUser(user);
        txn.setType(CoinTransaction.DONATE);
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCoins((long) -coins);
        txn.setBalanceAfter(user.getCoins());
        txn.setStoryId(story.getId());
        txn.setChapterLabel(story.getTitle());
        txn.setNote(note.isEmpty() ? null : note);
        txn.setCompletedAt(LocalDateTime.now());
        entities.persist(txn);
        shares.fromDonation(story, user.getId(), coins);
        entities.flush();
        return new Donated(story.getId(), coins, user.getCoins(), total(story.getId()));
    }

    private long total(Long storyId) {
        Long sum = entities.createQuery("""
                        select -sum(t.coins) from CoinTransaction t
                        where t.storyId = :story and t.type = 'DONATE' and t.status = 'SUCCESS'""", Long.class)
                .setParameter("story", storyId).getSingleResult();
        return sum == null ? 0 : sum;
    }

    // Top 10 người ủng hộ (tài khoản đã xóa không hiện, nhưng xu của họ vẫn tính vào tổng)
    @Transactional(readOnly = true)
    public Supporters supporters(Long storyId, String viewerId) {
        reading.visibleStory(storyId);
        List<Object[]> rows = entities.createQuery("""
                        select u.username, u.lastName, u.firstName, u.avatarImage, -sum(t.coins) from CoinTransaction t join t.user u
                        where t.storyId = :story and t.type = 'DONATE' and t.status = 'SUCCESS' and u.deletedAt is null
                        group by u.id, u.username, u.lastName, u.firstName, u.avatarImage
                        order by -sum(t.coins) desc, min(t.createAt) asc""", Object[].class)
                .setParameter("story", storyId).setMaxResults(10).getResultList();
        List<Supporter> top = new java.util.ArrayList<>();
        for (Object[] r : rows) {
            top.add(new Supporter(top.size() + 1, (String) r[0], name((String) r[0], (String) r[1], (String) r[2]),
                    reading.absoluteUrl((String) r[3]), ((Number) r[4]).longValue()));
        }
        long people = entities.createQuery("""
                        select count(distinct t.user.id) from CoinTransaction t
                        where t.storyId = :story and t.type = 'DONATE' and t.status = 'SUCCESS'""", Long.class)
                .setParameter("story", storyId).getSingleResult();
        long mine = 0;
        if (viewerId != null) {
            Long sum = entities.createQuery("""
                            select -sum(t.coins) from CoinTransaction t
                            where t.storyId = :story and t.type = 'DONATE' and t.status = 'SUCCESS' and t.user.id = :user""", Long.class)
                    .setParameter("story", storyId).setParameter("user", viewerId).getSingleResult();
            mine = sum == null ? 0 : sum;
        }
        return new Supporters(total(storyId), people, top, AMOUNTS, mine);
    }

    static String name(String username, String lastName, String firstName) {
        String name = Stream.of(lastName, firstName).filter(p -> p != null && !p.isBlank()).map(String::strip)
                .collect(Collectors.joining(" "));
        return name.isEmpty() ? username : name;
    }
}
