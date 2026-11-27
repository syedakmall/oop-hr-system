import { useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ClipboardCheck, Loader2 } from 'lucide-react';
import { api } from '../api';
import { EmptyState, ErrorState, Loading, ScorePill, useApi } from '../components/ui';
import { useToast } from '../components/Toast';
import { KPIS, lastCompletedQuarter } from '../utils';

const SCORE_LABELS = { 1: 'Poor', 2: 'Below', 3: 'Meets', 4: 'Strong', 5: 'Outstanding' };

export default function Reviews() {
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const { data, loading, error, reload } = useApi(() => Promise.all([api.employees(), api.reviews()]), []);
  const [employees, reviews] = data || [[], []];
  const active = employees.filter((e) => e.active);
  const nameOf = useMemo(() => Object.fromEntries(employees.map((e) => [e.id, e.name])), [employees]);

  const lastQ = lastCompletedQuarter();
  const [form, setForm] = useState({
    employeeId: params.get('employee') || '',
    year: lastQ.year,
    quarter: lastQ.quarter,
    quality: 3, delivery: 3, teamwork: 3, attendance: 3,
    comment: '',
  });
  const [saving, setSaving] = useState(false);

  // The list filter lives in the URL (?employee=E001)
  const filter = params.get('employee') || '';
  function setFilter(value) {
    const next = new URLSearchParams(params);
    if (value) next.set('employee', value); else next.delete('employee');
    setParams(next, { replace: true });
  }

  const overall = (form.quality + form.delivery + form.teamwork + form.attendance) / 4;
  // The last eight quarters, newest first (future quarters can't be reviewed)
  const periods = useMemo(() => {
    const now = new Date();
    let year = now.getFullYear();
    let quarter = Math.floor(now.getMonth() / 3) + 1;
    const list = [];
    for (let i = 0; i < 8; i++) {
      list.push({ year, quarter });
      quarter -= 1;
      if (quarter === 0) { quarter = 4; year -= 1; }
    }
    return list;
  }, []);

  async function submit(e) {
    e.preventDefault();
    if (!form.employeeId) {
      toast.info('Choose an employee', 'Select who you are reviewing first.');
      document.getElementById('r-emp')?.focus();
      return;
    }
    setSaving(true);
    try {
      const saved = await api.addReview(form);
      toast.success('Review saved', `${nameOf[saved.employeeId]}, ${saved.period}, overall ${saved.overall.toFixed(2)}`);
      setForm((f) => ({ ...f, comment: '' }));
      reload();
    } catch (err) {
      toast.error(err); // InvalidReviewScoreException, duplicate quarter, deactivated employee …
    } finally {
      setSaving(false);
    }
  }

  const shown = filter ? reviews.filter((r) => r.employeeId === filter) : reviews;

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Performance reviews</h1>
          <p>Quarterly reviews on four KPIs, each scored 1 to 5. One review per employee per quarter.</p>
        </div>
      </header>

      {loading && !data ? <Loading rows={8} label="Loading reviews" /> : error ? <ErrorState error={error} onRetry={reload} /> : (
        <div className="cols cols--side">
          <form className="panel" onSubmit={submit} noValidate>
            <div className="panel-head"><h2>New review</h2></div>
            <div className="panel-body stack" style={{ gap: 'var(--space-lg)' }}>
              <div className="form-grid review-who">
                <div className="field full">
                  <label htmlFor="r-emp">Employee</label>
                  <select id="r-emp" name="employeeId" className="select" value={form.employeeId}
                    onChange={(e) => setForm({ ...form, employeeId: e.target.value })}>
                    <option value="">Select employee</option>
                    {active.map((e) => <option key={e.id} value={e.id}>{e.name} ({e.id})</option>)}
                  </select>
                </div>
                <div className="field full">
                  <label htmlFor="r-period">Review period</label>
                  <select id="r-period" name="period" className="select" value={`${form.year}-${form.quarter}`}
                    onChange={(e) => {
                      const [year, quarter] = e.target.value.split('-').map(Number);
                      setForm({ ...form, year, quarter });
                    }}>
                    {periods.map((p) => (
                      <option key={`${p.year}-${p.quarter}`} value={`${p.year}-${p.quarter}`}>{p.year} Q{p.quarter}</option>
                    ))}
                  </select>
                </div>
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
                <div className="overall">
                  <div>
                    <div className="overall-label">Overall</div>
                    <div className="small muted">Average of the four scores</div>
                  </div>
                  <div className={`overall-figure ${overall >= 3.5 ? 'is-meets' : ''}`}>
                    {overall.toFixed(2)}<small>/ 5</small>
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

          <section aria-labelledby="all-reviews-h">
            <div className="section-head">
              <div>
                <h2 id="all-reviews-h">All reviews</h2>
              </div>
              <select className="select select--inline" aria-label="Show reviews for" value={filter} onChange={(e) => setFilter(e.target.value)}>
                <option value="">All employees</option>
                {employees.map((e) => <option key={e.id} value={e.id}>{e.name}</option>)}
              </select>
            </div>
            <p className="small muted list-count">{shown.length} review(s), newest first</p>
            {shown.length === 0 ? (
              <EmptyState icon={ClipboardCheck} title="No reviews yet" message="Reviews you save with the form appear here." />
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Period</th><th>Employee</th>
                      <th className="num"><abbr title="Quality of work">Q</abbr></th>
                      <th className="num"><abbr title="Delivery">D</abbr></th>
                      <th className="num"><abbr title="Teamwork">T</abbr></th>
                      <th className="num"><abbr title="Attendance">A</abbr></th>
                      <th className="num">Overall</th><th>Comment</th>
                    </tr>
                  </thead>
                  <tbody>
                    {shown.map((r) => (
                      <tr key={r.id}>
                        <td className="nowrap"><span className="mono">{r.period}</span></td>
                        <td>{nameOf[r.employeeId] || r.employeeId}</td>
                        <td className="num">{r.quality}</td><td className="num">{r.delivery}</td>
                        <td className="num">{r.teamwork}</td><td className="num">{r.attendance}</td>
                        <td className="num"><ScorePill score={r.overall} /></td>
                        <td className="clip" style={{ maxWidth: 160 }} title={r.comment}>{r.comment || 'No comment'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
