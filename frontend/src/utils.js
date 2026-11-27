// Small display helpers shared by the pages.

export const DEPARTMENTS = ['Engineering', 'Finance', 'Marketing', 'Operations'];
export const TYPES = [
  { value: 'FULL_TIME', label: 'Full-time' },
  { value: 'CONTRACT', label: 'Contract' },
  { value: 'INTERN', label: 'Intern' },
];
export const KPIS = [
  { key: 'quality', label: 'Quality of work' },
  { key: 'delivery', label: 'Delivery' },
  { key: 'teamwork', label: 'Teamwork' },
  { key: 'attendance', label: 'Attendance' },
];

export function formatRM(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) return 'Not set';
  return 'RM ' + Number(value).toLocaleString('en-MY', { maximumFractionDigits: 0 });
}

export function formatDate(iso) {
  if (!iso) return 'Not set';
  const d = new Date(iso + 'T00:00:00');
  return d.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
}

export function initials(name = '') {
  const words = name.split(' ').filter((w) => w && !['bin', 'binti', 'a/l', 'a/p'].includes(w.toLowerCase()));
  return ((words[0]?.[0] || '') + (words[words.length - 1]?.[0] || '')).toUpperCase();
}

export function scoreClass(score) {
  if (score === null || score === undefined) return '';
  if (score >= 4) return 'score-high';
  if (score >= 3.5) return 'score-mid';
  return 'score-low';
}

/** Mon to Fri days between two ISO dates (inclusive), only for the live preview; the backend re-checks. */
export function workingDays(startIso, endIso) {
  if (!startIso || !endIso) return 0;
  const start = new Date(startIso + 'T00:00:00');
  const end = new Date(endIso + 'T00:00:00');
  if (end < start) return 0;
  let days = 0;
  for (let d = new Date(start); d <= end; d.setDate(d.getDate() + 1)) {
    const day = d.getDay();
    if (day !== 0 && day !== 6) days++;
  }
  return days;
}

/** The most recently completed quarter, e.g. on 27 Nov 2026 -> { year: 2026, quarter: 3 }. */
export function lastCompletedQuarter(today = new Date()) {
  let quarter = Math.floor(today.getMonth() / 3); // current quarter minus one
  let year = today.getFullYear();
  if (quarter === 0) {
    quarter = 4;
    year -= 1;
  }
  return { year, quarter };
}

/** "InsufficientLeaveBalanceException" -> "Insufficient leave balance" */
export function prettyErrorName(name = '') {
  const words = name.replace(/Exception$/, '').replace(/([a-z])([A-Z])/g, '$1 $2');
  return words.charAt(0) + words.slice(1).toLowerCase();
}

/** Props that make a table row act as a link (click, Enter or Space). */
export function rowLink(navigate, to) {
  return {
    'data-href': to,
    tabIndex: 0,
    onClick: () => navigate(to),
    onKeyDown: (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        navigate(to);
      }
    },
  };
}
