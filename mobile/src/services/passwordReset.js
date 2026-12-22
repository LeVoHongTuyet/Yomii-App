// Kiểm tra dữ liệu màn quên mật khẩu trước khi gửi lên server. Lỗi ném ra là câu báo cho người dùng.
export function checkResetEmail(value) {
  const email = String(value ?? '').trim().toLowerCase();
  if (!email) throw new Error('Vui lòng nhập email.');
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) throw new Error('Email không hợp lệ.');
  return email;
}

// Giống quy tắc khi đăng ký: 8 đến 72 byte (chữ có dấu chiếm nhiều byte hơn)
export function checkResetCode(code, password, again) {
  if (!/^\d{6}$/.test(String(code ?? '').trim())) throw new Error('Vui lòng nhập đủ mã gồm 6 số.');
  if (!password || password.length < 8) throw new Error('Mật khẩu mới cần ít nhất 8 ký tự.');
  if (new TextEncoder().encode(password).length > 72) throw new Error('Mật khẩu quá dài.');
  if (password !== again) throw new Error('Hai mật khẩu mới chưa khớp nhau.');
}
