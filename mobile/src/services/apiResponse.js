const messages = {
  400: 'Dữ liệu gửi lên không hợp lệ.',
  401: 'Vui lòng đăng nhập lại.',
  403: 'Bạn không có quyền thực hiện thao tác này.',
  404: 'Không tìm thấy nội dung này.',
  408: 'Server phản hồi quá lâu. Vui lòng thử lại.',
  409: 'Dữ liệu vừa thay đổi. Vui lòng thử lại.',
  413: 'Tệp gửi lên quá lớn. Vui lòng chọn tệp nhỏ hơn.',
  415: 'Định dạng gửi lên không được hỗ trợ.',
  429: 'Bạn thao tác quá nhanh. Vui lòng đợi một lát rồi thử lại.',
  502: 'Máy chủ đang tạm ngưng. Vui lòng thử lại sau.',
  503: 'Máy chủ đang tạm ngưng. Vui lòng thử lại sau.',
  504: 'Server phản hồi quá lâu. Vui lòng thử lại.',
};

function fallback(status) {
  if (messages[status]) return messages[status];
  return status >= 500
    ? `Máy chủ gặp lỗi (mã ${status}). Vui lòng thử lại sau.`
    : `Yêu cầu không thành công (mã ${status}).`;
}

// Đọc nội dung server trả về. Lỗi có thể đến từ proxy hoặc Wi-Fi nên body có khi rỗng hoặc là HTML;
// khi đó báo lý do theo mã HTTP thay cho câu chung chung.
export function parseResponse(status, text) {
  let data = null;
  let valid = true;
  try {
    if (text.trim()) data = JSON.parse(text);
  } catch {
    valid = false;
  }
  if (status >= 200 && status < 300) {
    if (valid) return data;
    throw new Error('Server trả về dữ liệu không đọc được. Kiểm tra kết nối mạng rồi thử lại.');
  }
  const message = typeof data?.message === 'string' && data.message.trim();
  throw Object.assign(new Error(message || fallback(status)), { status });
}
