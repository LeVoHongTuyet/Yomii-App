// Nội dung trang Trợ giúp và Chính sách bảo mật (F12).
// Mỗi mục: { title, body } hoặc { title, items: [...] }. Câu hỏi thường gặp: { q, a }.

export const HELP_GUIDE = [
  {
    icon: 'compass-outline',
    title: 'Tìm truyện',
    body:
      'Trang chủ có truyện nổi bật, truyện thịnh hành và chương mới cập nhật; bấm “Xem tất cả” để xem hết từng mục. ' +
      'Tab Khám phá cho tìm theo tên, lọc theo loại truyện (truyện tranh, truyện chữ, truyện ngắn) và thể loại.',
  },
  {
    icon: 'book-outline',
    title: 'Đọc truyện',
    body:
      'Mở truyện rồi chọn chương để đọc. Truyện tranh kéo dọc, ảnh được tải trước vài trang. ' +
      'Truyện chữ chỉnh được cỡ chữ, khoảng cách dòng, màu nền và có thể nghe đọc to trong Cài đặt đọc truyện. ' +
      'Chương đã đọc được đánh dấu để bạn biết đọc tới đâu.',
  },
  {
    icon: 'library-outline',
    title: 'Tủ truyện',
    body:
      'Tủ truyện giữ truyện đang đọc, lịch sử đọc và truyện yêu thích. Khi đăng nhập, tủ truyện được đồng bộ ' +
      'giữa các máy; chưa đăng nhập thì chỉ lưu trên máy này.',
  },
  {
    icon: 'heart-outline',
    title: 'Yêu thích và bình luận',
    body:
      'Bấm trái tim ở trang truyện để lưu vào Yêu thích. Bình luận ở cuối trang truyện; bình luận của bạn xem lại ' +
      'được ở trang Cá nhân và xóa được bất cứ lúc nào.',
  },
  {
    icon: 'notifications-outline',
    title: 'Thông báo chương mới',
    body:
      'Bật Thông báo trong Cài đặt để nhận tin khi truyện bạn yêu thích ra chương mới. ' +
      'Tắt lúc nào cũng được, và điện thoại cũng có thể chặn thông báo của Yomii trong phần cài đặt máy.',
  },
  {
    icon: 'moon-outline',
    title: 'Giao diện',
    body: 'Chế độ tối trong Cài đặt có ba lựa chọn: Theo máy, Sáng hoặc Tối.',
  },
];

export const HELP_FAQ = [
  {
    q: 'Có cần tài khoản để đọc truyện không?',
    a: 'Không. Bạn đọc được mọi truyện đã đăng mà không cần đăng nhập. Tài khoản dùng để lưu yêu thích, bình luận, nhận thông báo và đồng bộ lịch sử đọc.',
  },
  {
    q: 'Quên mật khẩu thì làm sao?',
    a: 'Ở màn Đăng nhập, chọn “Quên mật khẩu?”, nhập email của tài khoản. Yomii gửi mã 6 số (dùng được 15 phút) để bạn đặt mật khẩu mới.',
  },
  {
    q: 'Vì sao không thấy lịch sử đọc trên máy khác?',
    a: 'Lịch sử chỉ đồng bộ khi bạn đăng nhập cùng một tài khoản trên cả hai máy và có mạng. Mở Tủ truyện và kéo xuống để tải lại.',
  },
  {
    q: 'Ảnh truyện tranh tải chậm?',
    a: 'Yomii tải trước các trang sắp đọc. Với mạng yếu, hãy chờ vài giây ở trang đầu hoặc kéo xuống để tải lại chương.',
  },
  {
    q: 'Không nhận được thông báo chương mới?',
    a: 'Kiểm tra Thông báo đang bật trong Cài đặt, điện thoại cho phép Yomii gửi thông báo và truyện đó nằm trong danh sách Yêu thích của bạn.',
  },
  {
    q: 'Muốn đổi email hoặc xóa tài khoản?',
    a: 'Tên, ảnh đại diện, ảnh bìa và mật khẩu đổi được trong Cài đặt. Xóa tài khoản: vào Cài đặt > Xóa tài khoản và nhập mật khẩu. Để đổi email, vui lòng liên hệ quản trị viên Yomii.',
  },
];

export const PRIVACY_UPDATED = '22/12/2026';

export const PRIVACY_SECTIONS = [
  {
    title: 'Yomii lưu những gì',
    items: [
      'Thông tin tài khoản: tên đăng nhập, họ tên, email và mật khẩu. Mật khẩu được mã hóa một chiều, không ai đọc được, kể cả quản trị viên.',
      'Ảnh đại diện và ảnh bìa bạn tự tải lên.',
      'Hoạt động đọc: truyện yêu thích, lịch sử và vị trí đọc, truyện đã xem gần đây, bình luận.',
      'Khi bật thông báo: mã thiết bị để gửi thông báo đến điện thoại của bạn.',
    ],
  },
  {
    title: 'Lưu trên máy của bạn',
    items: [
      'Phiên đăng nhập được giữ trong vùng lưu trữ bảo mật của điện thoại.',
      'Cài đặt đọc, giao diện, chương đã đánh dấu và thời gian đọc trong tuần chỉ lưu trên máy, không gửi lên máy chủ.',
    ],
  },
  {
    title: 'Dùng dữ liệu để làm gì',
    items: [
      'Đăng nhập, hiển thị trang cá nhân và đồng bộ tủ truyện giữa các máy.',
      'Gửi mã đặt lại mật khẩu đến email của bạn khi bạn yêu cầu.',
      'Báo chương mới của truyện bạn yêu thích, nếu bạn bật thông báo.',
      'Yomii không bán dữ liệu và không dùng dữ liệu để quảng cáo.',
    ],
  },
  {
    title: 'Dịch vụ bên ngoài',
    items: [
      'Email đặt lại mật khẩu được gửi qua dịch vụ email Brevo; Brevo chỉ nhận địa chỉ email và nội dung thư.',
      'Thông báo đẩy được gửi qua dịch vụ thông báo của Expo và Google/Apple; dịch vụ này chỉ nhận mã thiết bị và nội dung thông báo.',
    ],
  },
  {
    title: 'Bình luận là công khai',
    items: ['Bình luận hiện cho mọi người đọc truyện, kèm tên hiển thị và ảnh đại diện của bạn.'],
  },
  {
    title: 'Quyền của bạn',
    items: [
      'Sửa thông tin cá nhân, ảnh và mật khẩu trong Cài đặt; xóa bình luận, bỏ yêu thích, xóa truyện đã xem bất cứ lúc nào.',
      'Tắt thông báo trong Cài đặt thì mã thiết bị được xóa khỏi máy chủ.',
      'Đăng xuất sẽ xóa phiên đăng nhập trên máy.',
      'Bạn tự xóa tài khoản được trong Cài đặt > Xóa tài khoản. Dữ liệu vào thùng rác của quản trị viên rồi bị xóa hẳn.',
      'Muốn xem hoặc đổi email, vui lòng liên hệ quản trị viên Yomii.',
    ],
  },
];
