import { parseLocal } from './writer.js';

// Giai đoạn cuộc thi viết (backend trả phase)
const PHASES = {
  UPCOMING: { label: 'Sắp mở', color: '#6b6472', bg: '#efe9f3' },
  OPEN: { label: 'Đang nhận bài', color: '#1d7a4d', bg: '#dcf5e8' },
  VOTING: { label: 'Đang bình chọn', color: '#8200d9', bg: '#f3e8ff' },
  JUDGING: { label: 'Chờ công bố', color: '#b5650d', bg: '#fff1d9' },
  ANNOUNCED: { label: 'Đã công bố', color: '#c2410c', bg: '#fdeedc' },
  STOPPED: { label: 'Đã hủy', color: '#6b6472', bg: '#efe9f3' },
};

export function phaseInfo(phase) {
  return PHASES[phase] || PHASES.UPCOMING;
}

function short(date) {
  const p = (n) => String(n).padStart(2, '0');
  return `${p(date.getHours())}:${p(date.getMinutes())} ${p(date.getDate())}/${p(date.getMonth() + 1)}`;
}

// Câu nói mốc thời gian quan trọng nhất của giai đoạn hiện tại
export function deadlineText(contest) {
  const start = parseLocal(contest.startAt);
  const end = parseLocal(contest.endAt);
  const vote = parseLocal(contest.voteEndAt);
  switch (contest.phase) {
    case 'UPCOMING': return start ? `Mở nhận bài lúc ${short(start)}` : '';
    case 'OPEN': return end ? `Nhận bài tới ${short(end)}` : '';
    case 'VOTING': return vote ? `Bình chọn tới ${short(vote)}` : '';
    case 'JUDGING': return 'Đang chấm, sắp có kết quả';
    case 'ANNOUNCED': return 'Đã có kết quả';
    default: return '';
  }
}

// "Giải nhất 500 xu · Nhì 200 xu"
export function prizeText(contest) {
  const parts = [];
  if (contest.prize1 > 0) parts.push(`Giải nhất ${contest.prize1.toLocaleString('vi-VN')} xu`);
  if (contest.prize2 > 0) parts.push(`Nhì ${contest.prize2.toLocaleString('vi-VN')} xu`);
  if (contest.prize3 > 0) parts.push(`Ba ${contest.prize3.toLocaleString('vi-VN')} xu`);
  return parts.join(' · ');
}

export function placeLabel(place) {
  return place === 1 ? 'Giải nhất' : place === 2 ? 'Giải nhì' : place === 3 ? 'Giải ba' : '';
}
