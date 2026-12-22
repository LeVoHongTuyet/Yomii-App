package com.yomii_app.backend.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Gửi qua dịch vụ thông báo của Expo (https://docs.expo.dev/push-notifications/sending-notifications/).
// Mỗi lần gọi tối đa 100 thông báo; kết quả từng thông báo trả về theo đúng thứ tự gửi.
@Component
public class ExpoPushSender implements PushSender {
    private static final Logger log = LoggerFactory.getLogger(ExpoPushSender.class);
    static final int BATCH = 100;

    private final RestClient client;

    public ExpoPushSender(@Value("${app.push.expo-url:https://exp.host/--/api/v2/push/send}") String url,
                          @Value("${app.push.expo-access-token:}") String accessToken) {
        RestClient.Builder builder = RestClient.builder().baseUrl(url)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE);
        if (!accessToken.isBlank()) builder.defaultHeader("Authorization", "Bearer " + accessToken);
        this.client = builder.build();
    }

    @Override
    public Set<String> send(List<PushMessage> messages) {
        Set<String> gone = new HashSet<>();
        for (int start = 0; start < messages.size(); start += BATCH) {
            List<PushMessage> batch = messages.subList(start, Math.min(start + BATCH, messages.size()));
            try {
                Map<?, ?> reply = client.post().contentType(MediaType.APPLICATION_JSON)
                        .body(batch.stream().map(ExpoPushSender::payload).toList())
                        .retrieve().body(Map.class);
                Object tickets = reply == null ? null : reply.get("data");
                if (tickets instanceof List<?> list) {
                    for (int i = 0; i < list.size() && i < batch.size(); i++) {
                        if (list.get(i) instanceof Map<?, ?> ticket && "error".equals(ticket.get("status"))
                                && ticket.get("details") instanceof Map<?, ?> details
                                && "DeviceNotRegistered".equals(details.get("error"))) {
                            gone.add(batch.get(i).to());
                        }
                    }
                }
            } catch (RuntimeException e) {
                // Lỗi mạng hay dịch vụ Expo: bỏ đợt này, không làm hỏng việc đăng chương
                log.warn("Không gửi được {} thông báo chương mới: {}", batch.size(), e.getMessage());
            }
        }
        return gone;
    }

    private static Map<String, Object> payload(PushMessage message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("to", message.to());
        body.put("title", message.title());
        body.put("body", message.body());
        body.put("data", message.data());
        body.put("sound", "default");
        body.put("channelId", "new-chapters");
        return body;
    }
}
