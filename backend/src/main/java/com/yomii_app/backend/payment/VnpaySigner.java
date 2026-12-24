package com.yomii_app.backend.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

// Chữ ký VNPay (API 2.1.0): các trường vnp_ sắp theo tên, URL-encode, nối thành query string,
// rồi HMAC-SHA512 với hash secret, dạng hex. Kiểm IPN và lời gọi trả về theo cùng cách, bỏ trường hash ra.
final class VnpaySigner {
    static final String HASH = "vnp_SecureHash";
    static final String HASH_TYPE = "vnp_SecureHashType";

    private final byte[] secret;

    VnpaySigner(String hashSecret) {
        this.secret = hashSecret.getBytes(StandardCharsets.UTF_8);
    }

    String signedQuery(Map<String, String> fields) {
        String query = canonical(fields);
        return query + "&" + HASH + "=" + sign(query);
    }

    boolean verify(Map<String, String> fields) {
        String given = fields.get(HASH);
        if (given == null || given.isBlank()) return false;
        Map<String, String> unsigned = new TreeMap<>(fields);
        unsigned.remove(HASH);
        unsigned.remove(HASH_TYPE);
        byte[] expected = sign(canonical(unsigned)).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = given.toLowerCase().getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret, "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Không ký được dữ liệu VNPay", e);
        }
    }

    static String canonical(Map<String, String> fields) {
        return new TreeMap<>(fields).entrySet().stream()
                .filter(f -> f.getKey().startsWith("vnp_") && f.getValue() != null && !f.getValue().isEmpty())
                .map(f -> encode(f.getKey()) + "=" + encode(f.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.US_ASCII);
    }
}
