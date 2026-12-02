import { useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { CalendarDays, Info, Loader2 } from 'lucide-react';
import { api } from '../api';
import { EmptyState, ErrorState, LeaveTag, Loading, useApi } from '../components/ui';
import { useToast } from '../components/Toast';
import { formatDate } from '../utils';

const today = new Date().toISOString().slice(0, 10);
const LEAVE_TYPES = ['Annual', 'Medical', 'Emergency'];

export default function Leave() {
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const { data, loading, error, reload } = useApi(() => Promise.all([api.employees(), api.leave()]), []);
  const [employees, records] = data || [[], []];
  const active = employees.filter((e) => e.active);
  const byId = useMemo(() => Object.fromEntries(employees.map((e) => [e.id, e])), [employees]);

  const [form, setForm] = useState({ employeeId: '', type: 'Annual', startDate: today, endDate: today, reason: '' });
  const [saving, setSaving] = useState(false);
  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  // The list filter lives in the URL (?employee=E001)
  const filter = params.get('employee') || '';
  function setFilter(value) {
    const next = new URLSearchParams(params);
    if (value) next.set('employee', value); else next.delete('employee');
    setParams(next, { replace: true });
  }

  const { employeeId, type, startDate, endDate } = form;
  const balance = byId[employeeId]?.leaveBalance;
  const preview = useApi(() => api.previewLeave({ employeeId, type, startDate, endDate }),
    [employeeId, type, startDate, endDate]);
  const draft = preview.loading ? null : preview.data;

  async function submit(e) {
    e.preventDefault();
    if (!form.employeeId) {
      toast.info('Choose an employee', 'Select who is taking leave first.');
      document.getElementById('l-emp')?.focus();
      return;
    }
    setSaving(true);
    try {
      const saved = await api.addLeave(form);
      toast.success('Leave recorded', `${byId[saved.employeeId]?.name}, ${saved.type}, ${saved.days} day(s)`);
      setForm((f) => ({ ...f, reason: '' }));
      reload();
      preview.reload();
    } catch (err) {
      toast.error(err); // e.g. InsufficientLeaveBalanceException
    } finally {
      setSaving(false);
    }
  }

  const shown = filter ? records.filter((r) => r.employeeId === filter) : records;

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Leave</h1>
          <p>Annual leave is limited by each employee's yearly entitlement: 16, 12 or 8 days by type.</p>
        </div>
      </header>

      {loading && !data ? <Loading rows={8} label="Loading leave" /> : error ? <ErrorState error={error} onRetry={reload} /> : (
        <div className="cols cols--side">
          <form className="panel" onSubmit={submit} noValidate>
            <div className="panel-head"><h2>Log leave</h2></div>
            <div className="panel-body stack" style={{ gap: 'var(--space-md)' }}>
              <div className="field">
                <label htmlFor="l-emp">Employee</label>
                <select id="l-emp" name="employeeId" className="select" value={form.employeeId} onChange={set('employeeId')}>
                  <option value="">Select employee</option>
                  {active.map((e) => <option key={e.id} value={e.id}>{e.name} ({e.id})</option>)}
                </select>
              </div>

              {balance && (
                <div className="balance" aria-label={`Annual leave for ${balance.year}`}>
                  <div>
                    <div className="small muted">Entitlement</div>
                    <div className="balance-figure">{balance.entitlement}</div>
                  </div>
                  <div>
                    <div className="small muted">Used {balance.year}</div>
                    <div className="balance-figure">{balance.annualUsed}</div>
                  </div>
                  <div>
                    <div className="small muted">Remaining</div>
                    <div className="balance-figure balance-figure--on">{balance.remaining}</div>
                  </div>
                </div>
              )}

              <div className="field">
                <span className="field-label" id="l-type">Leave type</span>
                <div className="keys" role="group" aria-labelledby="l-type">
                  {LEAVE_TYPES.map((t) => (
                    <button key={t} type="button" aria-pressed={form.type === t}
                      onClick={() => setForm({ ...form, type: t })}>{t}</button>
                  ))}
                </div>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="l-start">Start date</label>
                  <input id="l-start" name="startDate" type="date" className="input" value={form.startDate} onChange={set('startDate')} />
                </div>
                <div className="field">
                  <label htmlFor="l-end">End date</label>
                  <input id="l-end" name="endDate" type="date" className="input" value={form.endDate} onChange={set('endDate')} />
                </div>
              </div>

              <div className="tally" aria-live="polite" aria-busy={preview.loading}>
                <span>This request</span>
                <b className="num">{draft ? `${draft.workingDays} working day(s)` : preview.loading ? 'Calculating...' : 'Preview unavailable'}</b>
              </div>
              {preview.error && <div className="small muted" role="status">{preview.error.message}{' '}
                <button type="button" className="btn btn--quiet btn--sm" onClick={preview.reload}>Retry</button>
              </div>}
              {draft?.warning && (
                <div className="note note--quiet" role="status">
                  <Info size={16} aria-hidden="true" />
                  <span>{draft.warning}</span>
                </div>
              )}
              {draft?.remainingAfter != null && !draft.insufficientBalance && (
                <p className="small muted">{draft.remainingAfter} annual day(s) will remain after this request.</p>
              )}

              <div className="field">
                <label htmlFor="l-reason">Reason</label>
                <textarea id="l-reason" name="reason" className="textarea" style={{ minHeight: 64 }} value={form.reason}
                  onChange={set('reason')} placeholder="Optional" />
              </div>

              <button type="submit" className="btn btn--primary btn--block" disabled={saving}>
                {saving && <Loader2 size={16} className="spin" aria-hidden="true" />} Record leave
              </button>
            </div>
          </form>

          <section aria-labelledby="leave-records-h">
            <div className="section-head">
              <h2 id="leave-records-h">Leave records</h2>
              <select className="select select--inline" aria-label="Show leave for" value={filter} onChange={(e) => setFilter(e.target.value)}>
                <option value="">All employees</option>
                {employees.map((e) => <option key={e.id} value={e.id}>{e.name}</option>)}
              </select>
            </div>
            <p className="small muted list-count">{shown.length} record(s), newest first</p>
            {shown.length === 0 ? <EmptyState icon={CalendarDays} title="No leave recorded" message="Leave you record with the form appears here." /> : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr><th>Employee</th><th>Type</th><th>Dates</th><th className="num">Days</th><th>Reason</th></tr>
                  </thead>
                  <tbody>
                    {shown.map((r) => (
                      <tr key={r.id}>
                        <td>{byId[r.employeeId]?.name || r.employeeId}</td>
                        <td><LeaveTag type={r.type} /></td>
                        <td><span className="mono nowrap">{formatDate(r.startDate)}</span>{r.endDate !== r.startDate && <> to <span className="mono nowrap">{formatDate(r.endDate)}</span></>}</td>
                        <td className="num">{r.days}</td>
                        <td className="clip" style={{ maxWidth: 160 }} title={r.reason}>{r.reason || 'None given'}</td>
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
