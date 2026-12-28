package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinTransaction;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

// Trình duyệt quay về sau khi trả tiền ở VNPay. Chữ ký hợp lệ thì xác nhận luôn (chạy local VNPay không gọi IPN được),
// rồi hiện trang kết quả có nút quay lại app. Không chuyển hướng 302 thẳng về app vì Chrome chặn mở app
// khi chuỗi chuyển hướng không còn thao tác của người dùng; bấm nút thì luôn mở được.
@Controller
public class VnpayReturnController {
    private final WalletService wallet;

    public VnpayReturnController(WalletService wallet) {
        this.wallet = wallet;
    }

    @GetMapping("/payment/vnpay-return")
    public String back(@RequestParam Map<String, String> fields, Model model) {
        var result = wallet.confirm(fields);
        CoinTransaction txn = result.txn();
        String status = result.result() == WalletService.Confirm.BAD_SIGNATURE || txn == null ? "INVALID" : txn.getStatus();
        if (txn != null && txn.getAppReturn() != null && result.result() != WalletService.Confirm.BAD_SIGNATURE) {
            model.addAttribute("appLink", UriComponentsBuilder.fromUriString(txn.getAppReturn())
                    .queryParam("txnRef", txn.getTxnRef()).queryParam("status", status).build().toUriString());
        }
        model.addAttribute("status", status);
        model.addAttribute("txn", txn);
        model.addAttribute("vipUntil", result.vipUntil());
        return "payment/result";
    }
}
