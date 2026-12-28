package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.payment.WalletService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Giao dịch xu (TT6): lọc theo người dùng, loại, trạng thái, ngày để đối soát với VNPay; cộng/trừ xu thủ công
@Controller
public class TransactionController {
    static final Map<String, String> TYPES = new LinkedHashMap<>();
    static final Map<String, String> STATUSES = new LinkedHashMap<>();
    static {
        TYPES.put(CoinTransaction.TOPUP, "Nạp xu");
        TYPES.put(CoinTransaction.UNLOCK, "Mở khóa chương");
        TYPES.put(CoinTransaction.ADJUST, "Điều chỉnh");
        TYPES.put(CoinTransaction.CHECKIN, "Điểm danh");
        TYPES.put(CoinTransaction.MISSION, "Nhiệm vụ");
        TYPES.put(CoinTransaction.GIFT, "Mã quà tặng");
        TYPES.put(CoinTransaction.VIP, "Gói tháng");
        TYPES.put(CoinTransaction.DONATE, "Ủng hộ truyện");
        STATUSES.put(CoinTransaction.SUCCESS, "Thành công");
        STATUSES.put(CoinTransaction.PENDING, "Đang chờ");
        STATUSES.put(CoinTransaction.FAILED, "Thất bại");
        STATUSES.put(CoinTransaction.EXPIRED, "Hết hạn");
    }
    static final int LIMIT = 1000;

    public record Filter(String user, String type, String status, LocalDate from, LocalDate to) {}

    private final EntityManager entities;
    private final WalletService wallet;

    public TransactionController(EntityManager entities, WalletService wallet) {
        this.entities = entities;
        this.wallet = wallet;
    }

    @GetMapping({"/admin/transactions", "/admin/transactions.html"})
    public String list(@RequestParam(required = false) String user, @RequestParam(required = false) String type,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       Model model) {
        Filter filter = new Filter(blank(user), TYPES.containsKey(type) ? type : null,
                STATUSES.containsKey(status) ? status : null, from, to);
        List<CoinTransaction> list = find(entities, filter, LIMIT);
        long revenue = list.stream().filter(t -> (CoinTransaction.TOPUP.equals(t.getType()) || CoinTransaction.VIP.equals(t.getType()))
                && CoinTransaction.SUCCESS.equals(t.getStatus())).mapToLong(t -> t.getAmount() == null ? 0 : t.getAmount()).sum();
        model.addAttribute("transactions", list);
        model.addAttribute("filter", filter);
        model.addAttribute("types", TYPES);
        model.addAttribute("statuses", STATUSES);
        model.addAttribute("revenue", revenue);
        model.addAttribute("limit", LIMIT);
        model.addAttribute("gatewayReady", wallet.gatewayReady());
        return "admin/transactions";
    }

    @PostMapping("/admin/transactions/adjust")
    public String adjust(@RequestParam(required = false) String username, @RequestParam(required = false) Long coins,
                         @RequestParam(required = false) String reason, Principal principal, RedirectAttributes redirect) {
        try {
            CoinTransaction txn = wallet.adjust(username, coins, reason, principal == null ? null : principal.getName());
            redirect.addFlashAttribute("successMessage", (coins > 0 ? "Đã cộng " : "Đã trừ ") + Math.abs(coins)
                    + " xu cho " + txn.getUsername() + ". Số dư mới: " + txn.getBalanceAfter() + " xu.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("formError", e.getMessage());
            redirect.addFlashAttribute("draftUser", username);
            redirect.addFlashAttribute("draftCoins", coins);
            redirect.addFlashAttribute("draftReason", reason);
        }
        return "redirect:/admin/transactions";
    }

    static List<CoinTransaction> find(EntityManager entities, Filter f, int limit) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        if (f.user() != null) where.append(" and lower(t.username) like :user");
        if (f.type() != null) where.append(" and t.type = :type");
        if (f.status() != null) where.append(" and t.status = :status");
        if (f.from() != null) where.append(" and t.createAt >= :from");
        if (f.to() != null) where.append(" and t.createAt < :to");
        TypedQuery<CoinTransaction> query = entities.createQuery(
                "select t from CoinTransaction t" + where + " order by t.createAt desc, t.id desc", CoinTransaction.class);
        if (f.user() != null) query.setParameter("user", "%" + f.user().toLowerCase() + "%");
        if (f.type() != null) query.setParameter("type", f.type());
        if (f.status() != null) query.setParameter("status", f.status());
        if (f.from() != null) query.setParameter("from", f.from().atStartOfDay());
        if (f.to() != null) query.setParameter("to", f.to().plusDays(1).atStartOfDay());
        return query.setMaxResults(limit).getResultList();
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
