import { useCallback, useEffect, useState } from 'react';
import { CircleAlert, Inbox, X } from 'lucide-react';
import { initials } from '../utils';

// Loads data from the API and tracks loading and errors
// eslint-disable-next-line react-refresh/only-export-components
export function useApi(loader, deps) {
  const depsKey = JSON.stringify(deps);
  const [version, setVersion] = useState(0); // reload() adds one to fetch again
  const [result, setResult] = useState({ key: null, depsKey: null, data: null, error: null });
  const key = `${depsKey}#${version}`;

  useEffect(() => {
    let cancelled = false;
    loader().then(
      (data) => !cancelled && setResult({ key, depsKey, data, error: null }),
      (error) => !cancelled && setResult({ key, depsKey, data: null, error }),
    );
    return () => { cancelled = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  const loading = result.key !== key;
  // keep old data on screen while reloading
  const data = result.depsKey === depsKey ? result.data : null;
  return { data, error: loading ? null : result.error, loading, reload };
}

// Grey placeholder rows shown while a list loads.
export function Loading({ rows = 5, label = 'Loading' }) {
  return (
    <div className="skel-rows" aria-busy="true" aria-live="polite">
      <span className="visually-hidden">{label}</span>
      {Array.from({ length: rows }, (_, i) => (
        <div className="skel-row" key={i}>
          <span className="skel" style={{ width: 36, height: 36, borderRadius: 999 }} />
          <span className="skel" style={{ width: `${34 + ((i * 17) % 30)}%`, height: 12 }} />
          <span className="skel" style={{ width: '14%', height: 12, marginLeft: 'auto' }} />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ title, message, icon: Icon = Inbox, action }) {
  return (
    <div className="state">
      <Icon size={22} aria-hidden="true" />
      <div className="state-title">{title}</div>
      {message && <p className="small">{message}</p>}
      {action}
    </div>
  );
}

export function ErrorState({ error, onRetry }) {
  return (
    <div className="state" role="alert">
      <CircleAlert size={22} aria-hidden="true" />
      <div className="state-title">This could not be loaded</div>
      <p className="small">{error?.message || String(error)}</p>
      {onRetry && <button type="button" className="btn btn--sm" onClick={onRetry}>Try again</button>}
    </div>
  );
}

// A person: initials, name, and up to two small facts under the name.
export function Who({ name, meta = [], large }) {
  return (
    <div className="who">
      <span className={`initials ${large ? 'initials--lg' : ''}`} aria-hidden="true">{initials(name)}</span>
      <div style={{ minWidth: 0 }}>
        <div className="who-name">{name}</div>
        {meta.length > 0 && <div className="who-meta">{meta.map((m, i) => <span key={i}>{m}</span>)}</div>}
      </div>
    </div>
  );
}

const TYPE_CLASS = { Intern: 'tag--intern', Contract: 'tag--contract', 'Full-time': 'tag--fulltime' };

// Employee type tag, coloured by type.
export function TypeTag({ employee }) {
  return <span className={`tag ${TYPE_CLASS[employee.typeLabel] || ''}`}>{employee.typeLabel}</span>;
}

// CSS class for a department colour, e.g. "dept--finance"
// eslint-disable-next-line react-refresh/only-export-components
export function deptClass(department = '') {
  const key = department.toLowerCase();
  return ['engineering', 'finance', 'marketing', 'operations'].includes(key) ? `dept--${key}` : '';
}

// Department name with a coloured dot.
export function DeptLabel({ department }) {
  return <span className={`dept ${deptClass(department)}`}>{department}</span>;
}

export function StatusTag({ active }) {
  return active ? <span className="tag tag--active">Active</span> : <span className="tag tag--off">Inactive</span>;
}

export function LeaveTag({ type }) {
  return <span className="tag">{type}</span>;
}

// Review score, highlighted when Java says it meets the promotion bar
export function ScorePill({ score, meets }) {
  if (score === null || score === undefined) return <span className="muted small">Not reviewed</span>;
  return <span className={`score ${meets ? 'score--meets' : ''}`}>{Number(score).toFixed(2)}</span>;
}

// Readiness score from 0 to 100, drawn as a ring with SVG.
export function ScoreRing({ value, size = 136 }) {
  const stroke = 10;
  const r = (size - stroke) / 2;
  const circumference = 2 * Math.PI * r;
  const offset = circumference * (1 - Math.min(100, Math.max(0, value)) / 100);
  return (
    <div style={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
      <svg width={size} height={size} style={{ transform: 'rotate(-90deg)' }} aria-hidden="true">
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--color-paper-3)" strokeWidth={stroke} />
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--color-accent)" strokeWidth={stroke}
          strokeLinecap="round" strokeDasharray={circumference} strokeDashoffset={offset} />
      </svg>
      <div className="ring-label">
        <span className="ring-figure">{value}</span>
        <span className="small muted">of 100</span>
      </div>
    </div>
  );
}

export function Modal({ title, onClose, children, footer, narrow }) {
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <div className="modal-scrim" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal ${narrow ? 'modal--narrow' : ''}`} role="dialog" aria-modal="true" aria-label={title}>
        <div className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close">
            <X size={18} aria-hidden="true" />
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer && <div className="modal-foot">{footer}</div>}
      </div>
    </div>
  );
}
