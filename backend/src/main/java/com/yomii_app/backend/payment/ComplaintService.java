package com.yomii_app.backend.payment;

import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.TopupComplaint;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

// GA16: khiếu nại nạp xu
@Service
public class ComplaintService {
    private final EntityManager entities;
    private final NoticeService notices;

    public ComplaintService(EntityManager entities, NoticeService notices) {
        this.entities = entities;
        this.notices = notices;
    }

    public record ComplaintItem(Long id, String txnRef, long amount, long coins, String message, String status,
                                String statusName, String reply, LocalDateTime createdAt, LocalDateTime handledAt) {}

    static ComplaintItem item(TopupComplaint c) {
        CoinTransaction t = c.getTransaction();
        return new ComplaintItem(c.getId(), t.getTxnRef(), t.getAmount() == null ? 0 : t.getAmount(), t.getCoins(), c.getMessage(),
                c.getStatus(), c.statusName(), c.getReply(), c.getCreateAt(), c.getHandledAt());
    }

    @Transactional
    public ComplaintItem create(String userId, String txnRef, String message) {
        User user = entities.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        String text = message == null ? "" : message.strip();
        if (text.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng mô tả vấn đề.");
        if (text.length() > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nội dung tối đa 500 ký tự.");
        CoinTransaction txn = entities.createQuery("""
                        select t from CoinTransaction t where t.txnRef = :ref and t.user.id = :user""", CoinTransaction.class)
                .setParameter("ref", txnRef == null ? "" : txnRef.strip()).setParameter("user", userId)
                .getResultStream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giao dịch."));
        if (!CoinTransaction.TOPUP.equals(txn.getType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ khiếu nại được giao dịch nạp xu.");
        }
        if (CoinTransaction.SUCCESS.equals(txn.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Giao dịch này đã cộng xu.");
        }
        long open = entities.createQuery("""
                        select count(c) from TopupComplaint c where c.transaction.id = :txn and c.status = :open""", Long.class)
                .setParameter("txn", txn.getId()).setParameter("open", TopupComplaint.OPEN).getSingleResult();
        if (open > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Giao dịch này đang chờ xử lý khiếu nại.");
        TopupComplaint complaint = new TopupComplaint();
        complaint.setUserId(userId);
        complaint.setUsername(user.getUsername());
        complaint.setTransaction(txn);
        complaint.setMessage(text);
        entities.persist(complaint);
        entities.flush();
        return item(complaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintItem> mine(String userId) {
        return entities.createQuery("""
                        select c from TopupComplaint c where c.userId = :user order by c.createAt desc""", TopupComplaint.class)
                .setParameter("user", userId).setMaxResults(50).getResultList().stream().map(ComplaintService::item).toList();
    }

    // ---------- Admin ----------
    @Transactional(readOnly = true)
    public List<TopupComplaint> list(String status) {
        boolean all = status == null || status.isBlank() || "ALL".equals(status);
        var query = entities.createQuery("select c from TopupComplaint c" + (all ? "" : " where c.status = :status")
                + " order by c.createAt desc", TopupComplaint.class);
        if (!all) query.setParameter("status", status);
        return query.setMaxResults(300).getResultList();
    }

    @Transactional(readOnly = true)
    public long openCount() {
        return entities.createQuery("select count(c) from TopupComplaint c where c.status = :open", Long.class)
                .setParameter("open", TopupComplaint.OPEN).getSingleResult();
    }

    // Đã đối chiếu VNPay thấy tiền về: ghi giao dịch thành công và cộng xu
    @Transactional
    public TopupComplaint approve(Long id, String reason, String actor) {
        TopupComplaint complaint = openComplaint(id);
        String note = reason(reason);
        CoinTransaction txn = entities.find(CoinTransaction.class, complaint.getTransaction().getId(), LockModeType.PESSIMISTIC_WRITE);
        if (CoinTransaction.SUCCESS.equals(txn.getStatus())) {
            throw new IllegalArgumentException("Giao dịch đã được cộng xu rồi (VNPay đã xác nhận). Hãy từ chối khiếu nại với lý do đã cộng.");
        }
        User user = txn.getUser();
        if (user == null) throw new IllegalArgumentException("Tài khoản của giao dịch đã bị xóa.");
        entities.lock(user, LockModeType.PESSIMISTIC_WRITE);
        entities.refresh(user);
        user.setCoins(user.getCoins() + txn.getCoins());
        txn.setStatus(CoinTransaction.SUCCESS);
        txn.setCompletedAt(LocalDateTime.now());
        txn.setBalanceAfter(user.getCoins());
        txn.setNote("Khiếu nại #" + complaint.getId() + ": " + note);
        txn.setActor(actor);
        complaint.setStatus(TopupComplaint.APPROVED);
        complaint.setReply(note);
        complaint.setHandledBy(actor);
        complaint.setHandledAt(LocalDateTime.now());
        notices.send(user, Notice.PAYMENT, "Khiếu nại nạp xu đã được giải quyết",
                "+" + txn.getCoins() + " xu cho giao dịch " + txn.getTxnRef() + ". " + note + ". Số dư: " + user.getCoins() + " xu.", null);
        return complaint;
    }

    @Transactional
    public TopupComplaint reject(Long id, String reason, String actor) {
        TopupComplaint complaint = openComplaint(id);
        String note = reason(reason);
        complaint.setStatus(TopupComplaint.REJECTED);
        complaint.setReply(note);
        complaint.setHandledBy(actor);
        complaint.setHandledAt(LocalDateTime.now());
        User user = entities.find(User.class, complaint.getUserId());
        notices.send(user, Notice.PAYMENT, "Khiếu nại nạp xu bị từ chối",
                "Giao dịch " + complaint.getTransaction().getTxnRef() + ": " + note, null);
        return complaint;
    }

    private TopupComplaint openComplaint(Long id) {
        TopupComplaint complaint = id == null ? null : entities.find(TopupComplaint.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (complaint == null) throw new IllegalArgumentException("Không tìm thấy khiếu nại.");
        if (!TopupComplaint.OPEN.equals(complaint.getStatus())) throw new IllegalArgumentException("Khiếu nại này đã được xử lý.");
        return complaint;
    }

    private static String reason(String reason) {
        String note = reason == null ? "" : reason.strip();
        if (note.isEmpty()) throw new IllegalArgumentException("Vui lòng ghi lý do.");
        if (note.length() > 255) throw new IllegalArgumentException("Lý do tối đa 255 ký tự.");
        return note;
    }
}
