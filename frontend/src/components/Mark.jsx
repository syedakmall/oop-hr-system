// OOP HR logo
export default function Mark({ size = 26 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 26 26" aria-hidden="true">
      <rect x="2" y="2" width="14" height="14" rx="4" fill="currentColor" />
      <rect x="10" y="10" width="14" height="14" rx="4" fill="none" stroke="currentColor" strokeWidth="2.5" />
    </svg>
  );
}
