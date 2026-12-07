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
  return 'RM ' + Number(value).toLocaleString('en-MY', { maximumFractionDigits: 2 });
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

// "InsufficientLeaveBalanceException" -> "Insufficient leave balance"
export function prettyErrorName(name = '') {
  const words = name.replace(/Exception$/, '').replace(/([a-z])([A-Z])/g, '$1 $2');
  return words.charAt(0) + words.slice(1).toLowerCase();
}

// Props that make a table row act as a link (click, Enter or Space).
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
