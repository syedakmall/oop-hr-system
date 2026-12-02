import { useState } from 'react';
import { Loader2 } from 'lucide-react';
import { api } from '../api';
import { ErrorState, Loading, useApi } from './ui';
import { useToast } from './Toast';
import { KPIS } from '../utils';

const SCORE_LABELS = { 1: 'Poor', 2: 'Below', 3: 'Meets', 4: 'Strong', 5: 'Outstanding' };

// Loads the quarters from Java first, then shows the form
export default function ReviewForm({ employee, onSaved }) {
  const periods = useApi(() => api.reviewPeriods(), []);
  if (periods.error) return <ErrorState error={periods.error} onRetry={periods.reload} />;
  if (!periods.data) return <Loading rows={3} label="Loading review periods" />;
  return <ReviewFields employee={employee} periods={periods.data} onSaved={onSaved} />;
}

// New review form. Java works out the score and checks the rules.
function ReviewFields({ employee, periods, onSaved }) {
  const toast = useToast();
  const [form, setForm] = useState({
    employeeId: employee.id,
    year: periods.year,
    quarter: periods.quarter,
    quality: 3,
    delivery: 3,
    teamwork: 3,
    attendance: 3,
    comment: '',
  });
  const [saving, setSaving] = useState(false);

  // live preview of the overall score, worked out by the backend
  const { quality, delivery, teamwork, attendance } = form;
  const preview = useApi(() => api.previewReview({ quality, delivery, teamwork, attendance }),
    [quality, delivery, teamwork, attendance]);

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    try {
      const saved = await api.addReview(form);
      toast.success('Review saved', `${employee.name}, ${saved.period}, overall ${saved.overall.toFixed(2)}`);
      onSaved(saved);
    } catch (err) {
      toast.error(err); // e.g. InvalidReviewScoreException
    } finally {
      setSaving(false);
    }
  }

  let previewNote = 'Average of the four scores';
  if (preview.loading) previewNote = 'Calculating average...';

  return (
    <form onSubmit={submit} noValidate>
      <div className="stack" style={{ gap: 'var(--space-lg)' }}>
        <div className="field">
          <label htmlFor="r-period">Review period</label>
          <select id="r-period" name="period" className="select" value={`${form.year}-${form.quarter}`}
            onChange={(e) => {
              const [year, quarter] = e.target.value.split('-').map(Number);
              setForm({ ...form, year, quarter });
            }}>
            {periods.periods.map((p) => (
              <option key={p.label} value={`${p.year}-${p.quarter}`}>{p.label}</option>
            ))}
          </select>
        </div>

        <fieldset className="ratings">
          <legend className="ratings-legend">
            <span className="field-label">Scores</span>
            <span className="small muted">1 poor, 5 outstanding</span>
          </legend>
          {KPIS.map((k) => (
            <div className="rating" key={k.key} role="group" aria-labelledby={`kpi-${k.key}`}>
              <div className="rating-label">
                <span id={`kpi-${k.key}`}>{k.label}</span>
                <span className="rating-word">{SCORE_LABELS[form[k.key]]}</span>
              </div>
              <div className="rating-scale">
                {[1, 2, 3, 4, 5].map((n) => (
                  <button key={n} type="button" aria-pressed={form[k.key] === n}
                    aria-label={`${k.label} ${n}, ${SCORE_LABELS[n]}`}
                    onClick={() => setForm({ ...form, [k.key]: n })}>
                    {n}
                  </button>
                ))}
              </div>
            </div>
          ))}
          <div className="overall" aria-live="polite" aria-busy={preview.loading}>
            <div>
              <div className="overall-label">Overall</div>
              <div className="small muted">
                {preview.error ? (
                  <>Preview unavailable. <button type="button" className="btn btn--quiet btn--sm" onClick={preview.reload}>Retry</button></>
                ) : previewNote}
              </div>
            </div>
            <div className={`overall-figure ${preview.data?.highlight ? 'is-meets' : ''}`}>
              {preview.data?.overall.toFixed(2) ?? '-'}<small>/ 5</small>
            </div>
          </div>
        </fieldset>

        <div className="field">
          <label htmlFor="r-comment">Comment</label>
          <textarea id="r-comment" name="comment" className="textarea" rows={3} value={form.comment}
            placeholder="Highlights, concerns, goals for next quarter"
            onChange={(e) => setForm({ ...form, comment: e.target.value })} />
        </div>

        <button type="submit" className="btn btn--primary btn--block" disabled={saving}>
          {saving && <Loader2 size={16} className="spin" aria-hidden="true" />} Save review
        </button>
      </div>
    </form>
  );
}
