package com.yomii_app.backend.contest;

import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.Contest;
import com.yomii_app.backend.entity.ContestEntry;
import com.yomii_app.backend.entity.ContestVote;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.EmailVerifyService;
import com.yomii_app.backend.writer.WriterService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// Cuộc thi viết: quản trị viên tạo, tác giả gửi truyện, bạn đọc bình chọn, quản trị viên công bố giải và trao xu
@Service
public class ContestService {
    static final int ENTRIES_PER_WRITER = 3;
    static final int MAX_PRIZE = 1_000_000;

    public record Card(Long id, String title, String theme, String phase, LocalDateTime startAt, LocalDateTime endAt,
                       LocalDateTime voteEndAt, int prize1, int prize2, int prize3, long entries, boolean newStoriesOnly) {}
    public record Entry(Long id, Long storyId, String title, String coverImage, String type, String author, String authorUsername,
                        long votes, Integer place, boolean mine) {}
    public record Detail(Card contest, String description, List<Entry> entries, Long myVote, boolean canVote, boolean canEnter) {}
    public record Eligible(Long storyId, String title, String coverImage, boolean entered, String problem) {}

    private final EntityManager entities;
    private final NoticeService notices;
    private final EmailVerifyService emailVerify;
    private final WriterService writers;

    public ContestService(EntityManager entities, NoticeService notices, EmailVerifyService emailVerify, WriterService writers) {
        this.entities = entities;
        this.notices = notices;
        this.emailVerify = emailVerify;
        this.writers = writers;
    }

    // ---------- Bạn đọc ----------
    @Transactional(readOnly = true)
    public List<Card> list() {
        List<Contest> all = entities.createQuery("select c from Contest c where c.stoppedAt is null order by c.startAt desc", Contest.class)
                .setMaxResults(50).getResultList();
        Map<Long, Long> counts = entryCounts();
        // Đang diễn ra lên trước, rồi sắp mở, cuối cùng là đã xong
        List<Card> cards = new ArrayList<>(all.stream().map(c -> card(c, counts.getOrDefault(c.getId(), 0L))).toList());
        cards.sort(java.util.Comparator.comparingInt(c -> switch (c.phase()) {
            case "OPEN", "VOTING" -> 0;
            case "UPCOMING" -> 1;
            case "JUDGING" -> 2;
            default -> 3;
        }));
        return cards;
    }

    @Transactional(readOnly = true)
    public Detail detail(Long id, String viewerId) {
        Contest contest = visible(id);
        List<Entry> list = entries(contest, viewerId);
        Long myVote = viewerId == null ? null : entities.createQuery(
                        "select v.entryId from ContestVote v where v.contestId = :c and v.userId = :u", Long.class)
                .setParameter("c", contest.getId()).setParameter("u", viewerId).getResultStream().findFirst().orElse(null);
        String phase = contest.phase();
        User viewer = viewerId == null ? null : entities.find(User.class, viewerId);
        boolean canEnter = "OPEN".equals(phase) && viewer != null && viewer.isWriter() && !viewer.isWriterBanned();
        return new Detail(card(contest, list.size()), contest.getDescription(), list, myVote,
                "OPEN".equals(phase) || "VOTING".equals(phase), canEnter);
    }

    @Transactional
    public Detail vote(User user, Long contestId, Long entryId) {
        Contest contest = visible(contestId);
        String phase = contest.phase();
        if (!"OPEN".equals(phase) && !"VOTING".equals(phase)) throw bad("Cuộc thi không trong thời gian bình chọn.");
        emailVerify.require(user);
        ContestEntry entry = entryId == null ? null : entities.find(ContestEntry.class, entryId);
        if (entry == null || !entry.getContest().getId().equals(contest.getId()) || !eligibleEntry(entry)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy truyện dự thi.");
        }
        if (user.getId().equals(entry.getUserId())) throw bad("Không bình chọn cho truyện của chính mình.");
        ContestVote vote = entities.createQuery("select v from ContestVote v where v.contestId = :c and v.userId = :u", ContestVote.class)
                .setParameter("c", contest.getId()).setParameter("u", user.getId())
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst().orElse(null);
        if (vote == null) entities.persist(new ContestVote(contest.getId(), entry.getId(), user.getId()));
        else vote.setEntryId(entry.getId());
        entities.flush();
        return detail(contest.getId(), user.getId());
    }

    @Transactional
    public Detail unvote(User user, Long contestId) {
        Contest contest = visible(contestId);
        String phase = contest.phase();
        if (!"OPEN".equals(phase) && !"VOTING".equals(phase)) throw bad("Cuộc thi không trong thời gian bình chọn.");
        entities.createQuery("delete from ContestVote v where v.contestId = :c and v.userId = :u")
                .setParameter("c", contest.getId()).setParameter("u", user.getId()).executeUpdate();
        return detail(contest.getId(), user.getId());
    }

    // ---------- Tác giả ----------
    @Transactional(readOnly = true)
    public List<Eligible> eligible(User user, Long contestId) {
        writers.writer(user);
        Contest contest = visible(contestId);
        List<Long> entered = entities.createQuery(
                        "select e.story.id from ContestEntry e where e.contest.id = :c and e.userId = :u", Long.class)
                .setParameter("c", contest.getId()).setParameter("u", user.getId()).getResultList();
        return entities.createQuery("""
                        select s from Story s where s.ownerId = :u and s.deletedAt is null order by s.updateAt desc""", Story.class)
                .setParameter("u", user.getId()).getResultList().stream()
                .map(s -> new Eligible(s.getId(), s.getTitle(), s.getCoverImage(), entered.contains(s.getId()), problem(contest, s)))
                .toList();
    }

    @Transactional
    public Detail enter(User user, Long contestId, Long storyId) {
        writers.writer(user);
        Contest contest = entities.find(Contest.class, contestId == null ? -1L : contestId, LockModeType.PESSIMISTIC_WRITE);
        if (contest == null || contest.getStoppedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc thi.");
        if (!"OPEN".equals(contest.phase())) throw bad("Cuộc thi không trong thời gian nhận bài.");
        Story story = writers.own(user, storyId);
        String problem = problem(contest, story);
        if (problem != null) throw bad(problem);
        long mine = entities.createQuery("select count(e) from ContestEntry e where e.contest.id = :c and e.userId = :u", Long.class)
                .setParameter("c", contest.getId()).setParameter("u", user.getId()).getSingleResult();
        boolean already = entities.createQuery("select count(e) from ContestEntry e where e.contest.id = :c and e.story.id = :s", Long.class)
                .setParameter("c", contest.getId()).setParameter("s", story.getId()).getSingleResult() > 0;
        if (already) throw bad("Truyện này đã dự thi.");
        if (mine >= ENTRIES_PER_WRITER) throw bad("Mỗi tác giả gửi tối đa " + ENTRIES_PER_WRITER + " truyện cho một cuộc thi.");
        entities.persist(new ContestEntry(contest, story, user.getId()));
        entities.flush();
        return detail(contest.getId(), user.getId());
    }

    @Transactional
    public Detail withdraw(User user, Long entryId) {
        writers.writer(user);
        ContestEntry entry = entryId == null ? null : entities.find(ContestEntry.class, entryId);
        if (entry == null || !user.getId().equals(entry.getUserId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bài dự thi.");
        Contest contest = entry.getContest();
        if (!"OPEN".equals(contest.phase())) throw bad("Chỉ rút bài được khi cuộc thi còn nhận bài.");
        entities.createQuery("delete from ContestVote v where v.entryId = :e").setParameter("e", entry.getId()).executeUpdate();
        entities.remove(entry);
        entities.flush();
        return detail(contest.getId(), user.getId());
    }

    // Truyện được dự thi: đã duyệt và đang hiện, (tùy cuộc thi) tạo sau khi cuộc thi mở
    private static String problem(Contest contest, Story story) {
        if (!"APPROVED".equals(story.getReview()) || !Boolean.TRUE.equals(story.getPublished())) return "Truyện cần được duyệt và đăng trước.";
        if (Boolean.TRUE.equals(contest.getNewStoriesOnly()) && story.getCreateAt() != null && story.getCreateAt().isBefore(contest.getStartAt())) {
            return "Cuộc thi chỉ nhận truyện mới viết từ ngày bắt đầu.";
        }
        return null;
    }

    // ---------- Quản trị ----------
    @Transactional(readOnly = true)
    public List<Contest> adminList() {
        return entities.createQuery("select c from Contest c order by c.createAt desc", Contest.class).setMaxResults(200).getResultList();
    }

    @Transactional(readOnly = true)
    public Contest find(Long id) {
        return id == null ? null : entities.find(Contest.class, id);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> entryCounts() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] r : entities.createQuery("""
                        select e.contest.id, count(e) from ContestEntry e
                        where e.story.deletedAt is null group by e.contest.id""", Object[].class).getResultList()) {
            counts.put((Long) r[0], (Long) r[1]);
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public List<Entry> adminEntries(Long id) {
        Contest contest = find(id);
        return contest == null ? List.of() : entries(contest, null);
    }

    @Transactional
    public Contest create(String title, String theme, String description, LocalDateTime startAt, LocalDateTime endAt,
                          LocalDateTime voteEndAt, Integer prize1, Integer prize2, Integer prize3, boolean newStoriesOnly, String actor) {
        String name = title == null ? "" : title.strip();
        if (name.isEmpty() || name.length() > 150) throw new IllegalArgumentException("Tên cuộc thi cần 1–150 ký tự.");
        if (startAt == null || endAt == null) throw new IllegalArgumentException("Hãy chọn ngày bắt đầu và kết thúc nhận bài.");
        if (!endAt.isAfter(startAt)) throw new IllegalArgumentException("Hạn nhận bài phải sau ngày bắt đầu.");
        if (endAt.isBefore(LocalDateTime.now())) throw new IllegalArgumentException("Hạn nhận bài đã qua.");
        LocalDateTime voteEnd = voteEndAt == null ? endAt.plusDays(7) : voteEndAt;
        if (voteEnd.isBefore(endAt)) throw new IllegalArgumentException("Hạn bình chọn phải từ hạn nhận bài trở đi.");
        if (java.time.Duration.between(startAt, voteEnd).toDays() > 180) throw new IllegalArgumentException("Cuộc thi dài tối đa 180 ngày.");
        Contest contest = new Contest();
        contest.setTitle(name);
        contest.setTheme(clip(theme, 200));
        contest.setDescription(clip(description, 2000));
        contest.setStartAt(startAt);
        contest.setEndAt(endAt);
        contest.setVoteEndAt(voteEnd);
        contest.setPrize1(prize(prize1));
        contest.setPrize2(prize(prize2));
        contest.setPrize3(prize(prize3));
        contest.setNewStoriesOnly(newStoriesOnly);
        contest.setCreatedBy(actor);
        entities.persist(contest);
        return contest;
    }

    @Transactional
    public Contest stop(Long id) {
        Contest contest = find(id);
        if (contest == null) throw new IllegalArgumentException("Không tìm thấy cuộc thi.");
        if (contest.getAnnouncedAt() != null) throw new IllegalArgumentException("Cuộc thi đã công bố kết quả, không hủy được.");
        if (contest.getStoppedAt() == null) contest.setStoppedAt(LocalDateTime.now());
        return contest;
    }

    // Công bố: winners = id bài dự thi theo thứ tự giải nhất, nhì, ba (bỏ trống được). Trao xu và báo cho tác giả.
    @Transactional
    public Contest announce(Long id, List<Long> winners) {
        Contest contest = id == null ? null : entities.find(Contest.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (contest == null || contest.getStoppedAt() != null) throw new IllegalArgumentException("Không tìm thấy cuộc thi.");
        if (contest.getAnnouncedAt() != null) throw new IllegalArgumentException("Cuộc thi đã công bố kết quả rồi.");
        if (LocalDateTime.now().isBefore(contest.getEndAt())) throw new IllegalArgumentException("Cuộc thi còn đang nhận bài.");
        List<Long> picked = winners == null ? List.of() : winners.stream().limit(3).toList();
        if (new LinkedHashSet<>(picked.stream().filter(Objects::nonNull).toList()).size() != picked.stream().filter(Objects::nonNull).count()) {
            throw new IllegalArgumentException("Mỗi truyện chỉ nhận một giải.");
        }
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < picked.size(); i++) {
            Long entryId = picked.get(i);
            if (entryId == null) continue;
            ContestEntry entry = entities.find(ContestEntry.class, entryId);
            if (entry == null || !entry.getContest().getId().equals(contest.getId()) || !eligibleEntry(entry)) {
                throw new IllegalArgumentException("Bài dự thi không hợp lệ.");
            }
            int place = i + 1;
            entry.setPlace(place);
            int coins = contest.prize(place);
            User owner = entities.find(User.class, entry.getUserId(), LockModeType.PESSIMISTIC_WRITE);
            if (owner == null || owner.getDeletedAt() != null) continue;
            if (coins > 0) {
                owner.setCoins(owner.getCoins() + coins);
                CoinTransaction txn = new CoinTransaction();
                txn.setUser(owner);
                txn.setType(CoinTransaction.CONTEST);
                txn.setStatus(CoinTransaction.SUCCESS);
                txn.setCoins((long) coins);
                txn.setBalanceAfter(owner.getCoins());
                txn.setStoryId(entry.getStory().getId());
                txn.setChapterLabel("Giải " + place + " · " + contest.getTitle());
                txn.setNote(contest.getTitle());
                txn.setCompletedAt(now);
                entities.persist(txn);
            }
            notices.send(owner, Notice.WRITER, "Chúc mừng! Truyện của bạn đạt giải " + place,
                    "\"" + entry.getStory().getTitle() + "\" đạt giải " + place + " cuộc thi " + contest.getTitle()
                            + (coins > 0 ? ". Bạn nhận " + coins + " xu." : "."), entry.getStory().getId());
        }
        contest.setAnnouncedAt(now);
        return contest;
    }

    // ---------- Chung ----------
    private Contest visible(Long id) {
        Contest contest = find(id);
        if (contest == null || contest.getStoppedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc thi.");
        return contest;
    }

    private static boolean eligibleEntry(ContestEntry e) {
        return e.getStory().getDeletedAt() == null;
    }

    // Bài dự thi kèm số phiếu: đã công bố thì xếp theo giải, còn lại theo số phiếu
    private List<Entry> entries(Contest contest, String viewerId) {
        Map<Long, Long> votes = new HashMap<>();
        for (Object[] r : entities.createQuery("""
                        select v.entryId, count(v) from ContestVote v where v.contestId = :c group by v.entryId""", Object[].class)
                .setParameter("c", contest.getId()).getResultList()) {
            votes.put((Long) r[0], (Long) r[1]);
        }
        List<ContestEntry> rows = entities.createQuery("""
                        select e from ContestEntry e join fetch e.story s where e.contest.id = :c and s.deletedAt is null
                        order by e.createAt""", ContestEntry.class)
                .setParameter("c", contest.getId()).getResultList();
        Map<String, User> owners = new HashMap<>();
        List<Entry> list = new ArrayList<>();
        for (ContestEntry e : rows) {
            User owner = owners.computeIfAbsent(e.getUserId(), uid -> entities.find(User.class, uid));
            Story s = e.getStory();
            list.add(new Entry(e.getId(), s.getId(), s.getTitle(), s.getCoverImage(), s.getType(),
                    owner == null ? "" : owner.getPenName(), owner == null ? "" : owner.getUsername(),
                    votes.getOrDefault(e.getId(), 0L), e.getPlace(), e.getUserId().equals(viewerId)));
        }
        list.sort(java.util.Comparator.comparing((Entry e) -> e.place() == null ? 99 : e.place())
                .thenComparing(Entry::votes, java.util.Comparator.reverseOrder()));
        return list;
    }

    private static Card card(Contest c, long entries) {
        return new Card(c.getId(), c.getTitle(), c.getTheme(), c.phase(), c.getStartAt(), c.getEndAt(), c.getVoteEndAt(),
                c.prize(1), c.prize(2), c.prize(3), entries, Boolean.TRUE.equals(c.getNewStoriesOnly()));
    }

    private static int prize(Integer value) {
        if (value == null || value < 0) return 0;
        if (value > MAX_PRIZE) throw new IllegalArgumentException("Giải thưởng tối đa " + MAX_PRIZE + " xu.");
        return value;
    }

    private static String clip(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String s = value.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
