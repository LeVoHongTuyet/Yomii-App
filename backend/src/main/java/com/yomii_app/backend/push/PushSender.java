package com.yomii_app.backend.push;

import java.util.List;
import java.util.Set;

// Gửi thông báo đẩy. Trả về các mã máy không còn dùng được (đã gỡ app, tắt thông báo) để xóa.
public interface PushSender {
    Set<String> send(List<PushMessage> messages);
}
