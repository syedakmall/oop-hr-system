import { Info, ShieldCheck } from 'lucide-react';
import './AI.css';

// An AI error, e.g. "AI is not connected. Add ILMU_API_KEY..."
export function AIError({ error }) {
  if (!error) return null;
  return (
    <div className="note note--quiet" role="alert">
      <Info size={16} aria-hidden="true" />
      <span>{error.message}</span>
    </div>
  );
}

// Shows what was sent to the AI
export function SentData({ what = 'Data', suffix = ', anonymised', children }) {
  if (!children) return null;
  return (
    <details className="sent-data">
      <summary>{`${what} sent to the AI${suffix}`}</summary>
      <pre>{children}</pre>
    </details>
  );
}

// Privacy line shown before an AI feature is used.
export function AIPrivacyNote({ children }) {
  return (
    <p className="ai-empty">
      <ShieldCheck size={18} aria-hidden="true" />
      <span>{children}</span>
    </p>
  );
}
