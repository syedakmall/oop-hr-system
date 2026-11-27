import { ArrowDownRight, ArrowUpRight, Minus } from 'lucide-react';
import { formatDate } from '../utils';
import './Progress.css';

// eslint-disable-next-line react-refresh/only-export-components
export const PERIODS = [
  { key: 'week', label: 'Last week' },
  { key: 'month', label: 'Last month' },
  { key: 'year', label: 'Last year' },
];

/** Week / month / year switch (a segmented control). */
export function PeriodKeys({ value, onChange, label = 'Compare with' }) {
  return (
    <div className="period-keys" role="group" aria-label={label}>
      <span className="period-label">{label}</span>
      <div className="keys">
        {PERIODS.map((p) => (
          <button key={p.key} type="button" aria-pressed={value === p.key} onClick={() => onChange(p.key)}>{p.label}</button>
        ))}
      </div>
    </div>
  );
}

/**
 * Signed change with an arrow. Colour = direction x whether up is good, and the arrow
 * and sign carry the meaning too, so it never relies on colour alone.
 */
export function Delta({ change, higherIsBetter = true, digits = 0, unit = '', since }) {
  if (change == null) return <span className="delta delta--none">No data to compare</span>;
  const rounded = Number(change.toFixed(digits));
  const sinceText = since ? ` since ${formatDate(since)}` : '';
  if (rounded === 0) {
    return <span className="delta delta--flat"><Minus size={14} aria-hidden="true" />No change{sinceText}</span>;
  }
  const up = rounded > 0;
  const good = up === higherIsBetter;
  const Icon = up ? ArrowUpRight : ArrowDownRight;
  return (
    <span className={`delta ${good ? 'delta--good' : 'delta--bad'}`}>
      <Icon size={14} aria-hidden="true" />
      {up ? '+' : '−'}{Math.abs(rounded).toFixed(digits)}{unit}{sinceText}
      <span className="visually-hidden">{good ? ' (better)' : ' (worse)'}</span>
    </span>
  );
}
