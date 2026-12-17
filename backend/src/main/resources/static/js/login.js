// Nút con mắt: hiện / ẩn mật khẩu ở trang đăng nhập
document.addEventListener('DOMContentLoaded', () => {
    const button = document.getElementById('togglePassword');
    const input = document.getElementById('password');
    if (!button || !input) return;
    button.addEventListener('click', () => {
        const show = input.type === 'password';
        input.type = show ? 'text' : 'password';
        button.setAttribute('aria-pressed', String(show));
        button.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
        button.querySelector('i').className = show ? 'bi bi-eye-slash' : 'bi bi-eye';
        input.focus();
    });
});
