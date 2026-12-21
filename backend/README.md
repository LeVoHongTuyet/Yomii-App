# Yomii backend

Ứng dụng Spring Boot, Thymeleaf và MySQL. Java 21 trở lên.

## Chạy local

Khởi động MySQL với database `yomii`, kiểm tra cấu hình trong
`src/main/resources/application.yaml`, rồi chạy:

```powershell
.\mvnw.cmd spring-boot:run
```

Cấu hình chung có khóa JWT cố định để chạy local. Nếu đặt `APP_JWT_SECRET`,
backend ưu tiên giá trị từ biến môi trường.

Khi triển khai, đặt `APP_JWT_SECRET` và chạy backend với cấu hình mặc định.
Tạo một khóa ngẫu nhiên riêng cho mỗi môi trường (ví dụ
`openssl rand -base64 32`) và lưu trong nơi quản lý secret hoặc cấu hình chạy
riêng trên máy. Dùng cùng giá trị qua các lần khởi động và trên các instance
của cùng môi trường.

Backend sẽ báo lỗi cấu hình nếu khóa trống hoặc ngắn hơn 32 byte UTF-8.
Khi đổi khóa, người dùng cần đăng nhập lại một lần.

Trang đăng nhập: http://localhost:8080/yomiiapp/admin/login

## Đăng nhập quản trị

- Tài khoản phải có `role = 'ADMIN'`, chưa bị xóa mềm và mật khẩu BCrypt.
- Tài khoản mặc định khi tạo entity mới có quyền `USER`; không được vào quản trị.
- Không có mật khẩu admin mặc định trong mã nguồn.
- Sau đăng nhập chuyển về dashboard. Thanh đầu trang hiển thị tên đăng nhập
  và nút Đăng xuất. Đăng xuất hủy phiên; phiên cũng hết hạn sau 30 phút không hoạt động.
- Các endpoint dữ liệu cũ bên ngoài `/admin` cũng yêu cầu quyền ADMIN.
- Form POST có CSRF token trong ô ẩn, kể cả form upload ảnh (UploadLimitFilter đọc
  multipart trước Spring Security nên token trong body vẫn được kiểm tra). Không đặt
  token trên URL và không tắt CSRF khi thêm chức năng mới.
- Khi cập nhật mật khẩu trong quản lý người dùng, hệ thống lưu BCrypt.
  Mật khẩu mới tối đa 72 byte UTF-8.

## Kiểm thử

Chạy toàn bộ test bằng H2 riêng, không tác động dữ liệu MySQL local:

```powershell
.\mvnw.cmd test '-Dspring.datasource.url=jdbc:h2:mem:yomii_tests;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER' '-Dspring.datasource.driver-class-name=org.h2.Driver' '-Dspring.datasource.username=sa' '-Dspring.datasource.password=' '-Dspring.jpa.hibernate.ddl-auto=create-drop'
```

`AdminAuthenticationTests` kiểm tra chuyển hướng đăng nhập, phân quyền,
thông tin sai, tài khoản đã xóa, session, logout, CSRF, form multipart và đổi mật khẩu.
