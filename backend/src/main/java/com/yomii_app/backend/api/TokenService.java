package com.yomii_app.backend.api;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.yomii_app.backend.dto.api.AccountDtos;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;

@Service
public class TokenService implements Converter<Jwt, AbstractAuthenticationToken> {
    private static final Duration LIFETIME = Duration.ofDays(7);

    private final UserRepository users;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    // Đặt APP_JWT_SECRET (từ 32 ký tự) trên server thật. Để trống thì mỗi lần chạy sinh khóa mới.
    public TokenService(UserRepository users, @Value("${app.jwt.secret:}") String secret) {
        this.users = users;
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        } else if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret phải dài ít nhất 32 ký tự.");
        }
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    public JwtDecoder decoder() {
        return decoder;
    }

    public AccountDtos.Token issue(User user) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(LIFETIME);
        var claims = JwtClaimsSet.builder()
                .subject(user.getId())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("pv", fingerprint(user))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccountDtos.Token(token, expiresAt, AccountDtos.Profile.of(user));
    }

    // Token hết hiệu lực khi tài khoản bị xóa hoặc đã đổi mật khẩu
    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        User user = users.findById(jwt.getSubject())
                .filter(u -> u.getDeletedAt() == null)
                .filter(u -> fingerprint(u).equals(jwt.getClaimAsString("pv")))
                .orElseThrow(() -> new InvalidBearerTokenException("Token không còn hiệu lực."));
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
    }

    private String fingerprint(User user) {
        try {
            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(user.getPassword()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
