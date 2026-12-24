package com.yomii_app.backend.payment;

import com.yomii_app.backend.entity.CoinTransaction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

// Cổng VNPay: tạo link thanh toán có chữ ký và kiểm chữ ký VNPay gửi về
@Component
public class VnpayGateway {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final int timeoutMinutes;

    public VnpayGateway(@Value("${app.vnpay.tmn-code:}") String tmnCode,
                        @Value("${app.vnpay.hash-secret:}") String hashSecret,
                        @Value("${app.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String payUrl,
                        @Value("${app.vnpay.timeout-minutes:15}") int timeoutMinutes) {
        this.tmnCode = tmnCode == null ? "" : tmnCode.strip();
        this.hashSecret = hashSecret == null ? "" : hashSecret.strip();
        this.payUrl = payUrl;
        this.timeoutMinutes = timeoutMinutes;
    }

    public boolean configured() {
        return !tmnCode.isEmpty() && !hashSecret.isEmpty();
    }

    public String tmnCode() {
        return tmnCode;
    }

    public int timeoutMinutes() {
        return timeoutMinutes;
    }

    public String payUrl(CoinTransaction txn, String returnUrl, String clientIp) {
        if (!configured()) throw new IllegalStateException("Chưa cấu hình cổng thanh toán VNPay.");
        ZonedDateTime created = txn.getCreateAt() == null ? ZonedDateTime.now(VN)
                : txn.getCreateAt().atZone(ZoneId.systemDefault()).withZoneSameInstant(VN);
        Map<String, String> fields = new HashMap<>();
        fields.put("vnp_Version", "2.1.0");
        fields.put("vnp_Command", "pay");
        fields.put("vnp_TmnCode", tmnCode);
        fields.put("vnp_Amount", String.valueOf(txn.getAmount() * 100));
        fields.put("vnp_CurrCode", "VND");
        fields.put("vnp_TxnRef", txn.getTxnRef());
        fields.put("vnp_OrderInfo", "Nap " + txn.getCoins() + " xu Yomii " + txn.getTxnRef());
        fields.put("vnp_OrderType", "other");
        fields.put("vnp_Locale", "vn");
        fields.put("vnp_ReturnUrl", returnUrl);
        fields.put("vnp_IpAddr", clientIp == null || clientIp.contains(":") ? "127.0.0.1" : clientIp);
        fields.put("vnp_CreateDate", created.format(TIME));
        fields.put("vnp_ExpireDate", created.plusMinutes(timeoutMinutes).format(TIME));
        return payUrl + "?" + new VnpaySigner(hashSecret).signedQuery(fields);
    }

    public boolean verify(Map<String, String> fields) {
        return configured() && new VnpaySigner(hashSecret).verify(fields);
    }

    // Ngày giờ VNPay ghi (vnp_PayDate) theo giờ máy chủ; sai định dạng thì lấy giờ hiện tại
    static LocalDateTime payDate(String value) {
        try {
            return java.time.LocalDateTime.parse(value, TIME).atZone(VN)
                    .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (RuntimeException e) {
            return LocalDateTime.now();
        }
    }
}
