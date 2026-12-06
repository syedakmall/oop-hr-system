import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Award, CircleCheck, CircleMinus, History, Info, Loader2, Scale, TrendingUp, X } from 'lucide-react';
import { api } from '../api';
import { DeptLabel, EmptyState, ErrorState, Loading, Modal, ScoreRing, TypeTag, Who, useApi } from '../components/ui';
import { useToast } from '../components/Toast';
import { AIError, AIPrivacyNote, SentData } from '../components/AI';
import SalaryInput from '../components/SalaryInput';
import { formatDate, formatRM, initials, rowLink } from '../utils';
import './Promotions.css';

const TABS = [
  { key: 'ready', label: 'Ready for promotion', icon: Award },
  { key: 'assess', label: 'Assess employee', icon: TrendingUp },
  { key: 'compare', label: 'Compare candidates', icon: Scale },
  { key: 'history', label: 'History', icon: History },
];

export default function Promotions() {
  const [params, setParams] = useSearchParams();
  // ?employee=E001 opens the assess tab
  const tab = params.get('tab') || (params.get('employee') ? 'assess' : 'ready');
  const employeesApi = useApi(() => api.employees(), []);

  function changeTab(key) {
    const next = new URLSearchParams(params);
    next.set('tab', key);
    setParams(next, { replace: true });
  }

  function panel() {
    if (employeesApi.loading && !employeesApi.data) return <Loading rows={6} />;
    if (employeesApi.error) return <ErrorState error={employeesApi.error} onRetry={employeesApi.reload} />;
    const active = employeesApi.data.filter((e) => e.active);
    if (tab === 'ready') return <ReadyTab />;
    if (tab === 'compare') return <CompareTab employees={active} />;
    if (tab === 'history') return <HistoryTab />;
    return <AssessTab employees={active} onChanged={employeesApi.reload} />;
  }

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Promotion Centre</h1>
          <p>Check the rules, read the readiness score, ask the AI for a second opinion. Then decide.</p>
        </div>
      </header>

      <div className="tabs" role="tablist" aria-label="Promotion Centre">
        {TABS.map(({ key, label, icon: Icon }) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => changeTab(key)}>
            <Icon size={16} aria-hidden="true" /> {label}
          </button>
        ))}
      </div>

      <div role="tabpanel">{panel()}</div>
    </div>
  );
}

// ---- Ready tab: everyone who passes every promotion rule today ----

function ReadyTab() {
  const navigate = useNavigate();
  const { data, loading, error, reload } = useApi(() => api.dashboard(), []);
  if (loading && !data) return <Loading rows={6} label="Finding who is ready" />;
  if (error) return <ErrorState error={error} onRetry={reload} />;
  const ready = data.eligibleEmployees;

  return (
    <section aria-labelledby="ready-h">
      <div className="section-head">
        <h2 id="ready-h">Ready for promotion</h2>
        <p>{ready.length} {ready.length === 1 ? 'person passes' : 'people pass'} every rule today. Open one to assess and promote.</p>
      </div>
      {ready.length === 0 ? (
        <EmptyState icon={Award} title="Nobody is eligible right now"
          message="Employees appear here once they pass every promotion rule." />
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr><th>Employee</th><th>Type</th><th className="hide-narrow">Grade</th><th>Readiness</th></tr>
            </thead>
            <tbody>
              {ready.map((e) => (
                <tr key={e.id} {...rowLink(navigate, `/promotions?tab=assess&employee=${e.id}`)}>
                  <td><Who name={e.name} meta={[<DeptLabel key="dept" department={e.department} />, <span key="grade" className="mono show-narrow">{e.gradeCode}</span>]} /></td>
                  <td><TypeTag employee={e} /></td>
                  <td className="hide-narrow"><span className="mono">{e.gradeCode}</span></td>
                  <td>
                    <div className="readiness-bar" title={`Readiness ${e.readinessScore} out of 100`}>
                      <div className="meter" aria-hidden="true"><span style={{ '--v': e.readinessScore / 100 }} /></div>
                      <span className="readiness-num">{e.readinessScore}<span className="visually-hidden"> out of 100</span></span>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

// ---- Assess tab ----

function AssessTab({ employees, onChanged }) {
  const [params, setParams] = useSearchParams();
  const employeeId = params.get('employee') || '';
  const check = useApi(() => (employeeId ? api.checkPromotion(employeeId) : Promise.resolve(null)), [employeeId]);

  function select(id) {
    const next = new URLSearchParams(params);
    if (id) next.set('employee', id); else next.delete('employee');
    setParams(next, { replace: true });
  }

  return (
    <>
      <div className="picker">
        <label htmlFor="p-emp" className="field-label">Employee</label>
        <select id="p-emp" name="employee" className="select" value={employeeId} onChange={(e) => select(e.target.value)}>
          <option value="">Select an employee to assess</option>
          {employees.map((e) => (
            <option key={e.id} value={e.id}>{e.name} ({e.id}), {e.typeLabel} {e.gradeCode}</option>
          ))}
        </select>
      </div>

      {!employeeId ? (
        <EmptyState icon={TrendingUp} title="No employee selected"
          message="Pick an employee above to see their eligibility checklist and readiness score." />
      ) : check.loading && !check.data ? <Loading rows={6} label="Checking promotion rules" />
        : check.error ? <ErrorState error={check.error} onRetry={check.reload} />
          : check.data && (
            <AssessmentView key={check.data.employee.id + check.data.employee.grade + check.data.employee.type}
              a={check.data} onPromoted={() => { check.reload(); onChanged(); }} />
          )}
    </>
  );
}

function AssessmentView({ a, onPromoted }) {
  return (
    <div className="assess">
      <div className="stack" style={{ gap: 'var(--space-xl)' }}>
        <Slip a={a} />
        <PromoteCard a={a} onPromoted={onPromoted} />
      </div>
      <div className="stack" style={{ gap: 'var(--space-xl)' }}>
        <ReadinessSection readiness={a.readiness} />
        <AIReportCard employeeId={a.employee.id} />
      </div>
    </div>
  );
}

// Rule checklist with an Eligible / Not eligible stamp
function Slip({ a }) {
  const e = a.employee;
  const conversion = a.promotionType === 'Conversion to full-time';
  const target = a.targetGrade
    ? conversion ? 'for conversion to full-time G1' : `for promotion to ${a.targetGrade.code}`
    : 'already at the top grade';

  return (
    <article className="panel slip" aria-labelledby="slip-name">
      <div className="slip-top">
        <div>
          <h2 className="slip-name" id="slip-name"><Link to={`/employees/${e.id}`}>{e.name}</Link></h2>
          <p className="muted slip-role">{e.position} <DeptLabel department={e.department} /></p>
          <div className="tags">
            <span className="tag mono">{e.id}</span>
            <TypeTag employee={e} />
            <span className="tag mono">{e.gradeCode}</span>
            <span className="tag num">{formatRM(e.salary)} a month</span>
          </div>
        </div>
        <div className={`stamp ${a.eligible ? '' : 'stamp--off'}`} role="status">
          <span className="stamp-word">{a.eligible ? 'Eligible' : 'Not eligible'}</span>
          <span className="stamp-meta">{a.checkedOn}</span>
        </div>
      </div>

      <div className="slip-stub">
        <span>{a.promotionType} rules, {e.typeLabel.toLowerCase()} staff</span>
        <span>{target}</span>
      </div>

      <ol className="checklist">
        {a.checks.map((c) => (
          <li key={c.rule} className={c.passed ? 'is-pass' : 'is-fail'}>
            {c.passed
              ? <CircleCheck size={18} aria-label="Passed" />
              : <CircleMinus size={18} aria-label="Not met" />}
            <div>
              <div className="rule">{c.rule}</div>
              <div className="detail">{c.detail}</div>
            </div>
          </li>
        ))}
      </ol>
    </article>
  );
}

function ReadinessSection({ readiness }) {
  return (
    <section aria-labelledby="ready-h">
      <div className="section-head">
        <h2 id="ready-h">Readiness score</h2>
        <span className={`tag ${readiness.band === 'Strong' ? 'tag--active' : ''}`}>{readiness.band}</span>
      </div>
      <p className="small muted" style={{ paddingTop: 'var(--space-xs)' }}>Rule-based, calculated by the system from reviews, trend, tenure and attendance.</p>
      <div className="readiness">
        <ScoreRing value={readiness.total} />
        <div className="breakdown">
          {readiness.components.map((c) => (
            <div key={c.name}>
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <span className="bd-name">{c.name}</span>
                <span className="small num"><b>{c.points.toFixed(1)}</b> <span className="muted">of {c.max}</span></span>
              </div>
              <div className="meter" style={{ height: 6, marginTop: 'var(--space-2xs)' }}><span style={{ '--v': c.points / c.max }} /></div>
              <div className="bd-detail">{c.detail}</div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}

function AIReportCard({ employeeId }) {
  const [report, setReport] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);

  async function generate() {
    setLoading(true);
    setError(null);
    try {
      setReport(await api.aiReport(employeeId));
    } catch (err) {
      setReport(null);
      setError(err);
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="ai-h">
      <div className="panel-head">
        <div>
          <h2 id="ai-h">AI promotion report</h2>
          <p>A second opinion from ILMU on anonymised data</p>
        </div>
        <button type="button" className="btn btn--sm" onClick={generate} disabled={loading}>
          {loading && <Loader2 size={15} className="spin" aria-hidden="true" />}
          {report ? 'Regenerate' : 'Generate AI report'}
        </button>
      </div>
      <div className="panel-body">
        {loading ? <Loading rows={3} label="Asking the AI, up to 15 seconds" /> : error ? <AIError error={error} /> : !report ? (
          <AIPrivacyNote>
            Only performance data is sent, never names, gender, age or race. The AI recommends; you decide.
          </AIPrivacyNote>
        ) : <AIReport report={report} />}
      </div>
    </section>
  );
}

function AIReport({ report }) {
  return (
    <div className="stack" style={{ gap: 'var(--space-md)' }}>
      <div className="row">
        <span className="muted">Recommendation</span>
        <span className={`tag ${report.recommendation === 'Ready' ? 'tag--active' : report.recommendation === 'Not Yet' ? 'tag--off' : ''}`}>
          {report.recommendation}
        </span>
      </div>
      <div className="two-lists">
        <div>
          <h3 className="list-title">Strengths</h3>
          <ul className="points">{report.strengths.map((s) => <li key={s}>{s}</li>)}</ul>
        </div>
        <div>
          <h3 className="list-title">Development areas</h3>
          <ul className="points">{report.developmentAreas.map((s) => <li key={s}>{s}</li>)}</ul>
        </div>
      </div>
      <p className="justification">{report.justification}</p>

      <SentData>{report.anonymisedProfile}</SentData>
    </div>
  );
}

function PromoteCard({ a, onPromoted }) {
  const toast = useToast();
  const [salary, setSalary] = useState(a.suggestedSalary || '');
  const [note, setNote] = useState('');
  const [confirming, setConfirming] = useState(false);
  const [saving, setSaving] = useState(false);
  const target = a.targetGrade;
  const value = Number(salary);
  const conversion = a.promotionType === 'Conversion to full-time';

  async function promote() {
    setSaving(true);
    try {
      const result = await api.promote(a.employee.id, value, note);
      toast.success(conversion ? 'Converted to full-time' : 'Promotion recorded',
        `${result.employee.name} is now ${result.employee.typeLabel} ${result.employee.gradeCode} at ${formatRM(result.employee.salary)}`);
      setConfirming(false);
      onPromoted();
    } catch (err) {
      toast.error(err); // e.g. NotEligibleForPromotionException
      setConfirming(false);
    } finally {
      setSaving(false);
    }
  }

  if (!target) {
    return (
      <section className="panel" aria-labelledby="promote-h">
        <div className="panel-head"><h2 id="promote-h">Promote</h2></div>
        <div className="panel-body"><div className="note note--quiet"><Info size={16} aria-hidden="true" />Already at the highest grade (G5).</div></div>
      </section>
    );
  }

  return (
    <section className="panel" aria-labelledby="promote-h">
      <div className="panel-head">
        <div>
          <h2 id="promote-h">{conversion ? 'Convert to full-time' : 'Promote'}</h2>
          <p>The final decision is yours</p>
        </div>
      </div>
      <div className="panel-body stack" style={{ gap: 'var(--space-md)' }}>
        <dl className="move">
          <div>
            <dt>Current</dt>
            <dd className="mono">{conversion ? 'Intern' : a.currentGrade?.code}</dd>
            <dd className="small muted num">{formatRM(a.employee.salary)}</dd>
          </div>
          <div>
            <dt>New</dt>
            <dd className="mono move-to">{conversion ? 'Full-time G1' : target.code}</dd>
            <dd className="small muted">{target.title}</dd>
          </div>
        </dl>

        <div className="form-grid">
          <div className="field">
            <label htmlFor="p-salary">New monthly salary (RM)</label>
            <SalaryInput id="p-salary" name="newSalary" value={salary} min={target.minSalary} max={target.maxSalary}
              onChange={setSalary} disabled={!a.eligible} aria-describedby="p-band" />
          </div>
          <div className="field">
            <label htmlFor="p-note">Note (optional)</label>
            <input id="p-note" name="note" className="input" value={note} onChange={(e) => setNote(e.target.value)} disabled={!a.eligible}
              placeholder={conversion ? 'Converted from Intern' : `${a.currentGrade?.code} to ${target.code}`} />
          </div>
          <p id="p-band" className="hint full">
            Allowed {target.code} band: {formatRM(target.minSalary)} to {formatRM(target.maxSalary)}
          </p>
        </div>

        {!a.eligible && (
          <div className="note note--quiet"><CircleMinus size={16} aria-hidden="true" /><span>{a.reason}</span></div>
        )}

        <button type="button" className="btn btn--primary btn--block" disabled={!a.eligible || salary === ''} onClick={() => setConfirming(true)}>
          <TrendingUp size={16} aria-hidden="true" /> {conversion ? 'Convert to full-time' : `Promote to ${target.code}`}
        </button>
      </div>

      {confirming && (
        <Modal narrow title="Confirm promotion" onClose={() => setConfirming(false)}
          footer={
            <>
              <button type="button" className="btn btn--quiet" onClick={() => setConfirming(false)}>Cancel</button>
              <button type="button" className="btn btn--primary" onClick={promote} disabled={saving}>
                {saving && <Loader2 size={15} className="spin" aria-hidden="true" />} Confirm
              </button>
            </>
          }>
          <p>
            {conversion ? 'Convert ' : 'Promote '}<b>{a.employee.name}</b>
            {conversion ? ' to a full-time G1 employee' : ` from ${a.currentGrade?.code} to ${target.code}`} with a monthly
            salary of <b>{formatRM(value)}</b>?
          </p>
          <p className="muted small" style={{ marginTop: 'var(--space-sm)' }}>This is saved to the promotion history immediately.</p>
        </Modal>
      )}
    </section>
  );
}

// ---- Compare tab: AI ranks 2 or 3 anonymised candidates ----

function CompareTab({ employees }) {
  const [selected, setSelected] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);
  const byId = Object.fromEntries(employees.map((e) => [e.id, e]));

  function add(id) {
    if (id && !selected.includes(id) && selected.length < 3) setSelected([...selected, id]);
  }

  async function compare() {
    setLoading(true);
    setResult(null);
    setError(null);
    try {
      setResult(await api.aiCompare(selected));
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="stack" style={{ gap: 'var(--space-xl)' }}>
      <section className="panel" aria-labelledby="cand-h">
        <div className="panel-head">
          <div>
            <h2 id="cand-h">Candidates for one promotion slot</h2>
            <p>Choose 2 or 3 employees. The AI sees them only as Candidate A, B and C.</p>
          </div>
        </div>
        <div className="panel-body row row--wrap">
          {selected.map((id) => (
            <span key={id} className="chip">
              <span className="initials chip-initials" aria-hidden="true">{initials(byId[id]?.name)}</span>
              {byId[id]?.name}
              <button type="button" onClick={() => setSelected(selected.filter((s) => s !== id))} aria-label={`Remove ${byId[id]?.name}`}>
                <X size={14} aria-hidden="true" />
              </button>
            </span>
          ))}
          {selected.length < 3 && (
            <select className="select" style={{ width: 280 }} value="" aria-label="Add a candidate" onChange={(e) => add(e.target.value)}>
              <option value="">Add a candidate</option>
              {employees.filter((e) => !selected.includes(e.id)).map((e) => (
                <option key={e.id} value={e.id}>{e.name} ({e.gradeCode}, {e.department})</option>
              ))}
            </select>
          )}
          <div className="spacer" />
          <button type="button" className="btn btn--primary" disabled={selected.length < 2 || loading} onClick={compare}>
            {loading && <Loader2 size={16} className="spin" aria-hidden="true" />} Compare with AI
          </button>
        </div>
      </section>

      {loading && <Loading rows={3} label="Comparing candidates, up to 15 seconds" />}

      {!loading && <AIError error={error} />}

      {!loading && !result && !error && (
        <EmptyState icon={Scale} title="No comparison yet"
          message="Add two or three candidates, then compare them to see a ranking with reasons." />
      )}

      {result && (
        <section aria-labelledby="rank-h">
          <div className="section-head"><h2 id="rank-h">Ranking</h2></div>
          <div className="stack" style={{ gap: 'var(--space-md)', paddingTop: 'var(--space-md)' }}>
            {result.summary && <p className="justification">{result.summary}</p>}
            <ol className="ranking" style={{ '--cols': result.ranking.length }}>
              {result.ranking.map((r) => (
                <li key={r.employeeId} className={r.rank === 1 ? 'is-first' : ''}>
                  <div className="rank-num">{r.rank}</div>
                  <Who name={r.name} meta={[<DeptLabel key="dept" department={r.department} />, r.typeLabel]} />
                  <div className="row" style={{ marginTop: 'var(--space-sm)' }}>
                    <span className="tag mono">{r.gradeCode}</span>
                    <span className="tag num">Readiness {r.readinessScore}</span>
                    <span className={`tag ${r.eligible ? 'tag--active' : 'tag--off'}`}>{r.eligible ? 'Eligible' : 'Not eligible'}</span>
                  </div>
                  <p className="rank-reason">{r.reasoning}</p>
                  <div className="row small" style={{ gap: 'var(--space-md)' }}>
                    <Link to={`/employees/${r.employeeId}`}>View record</Link>
                    <Link to={`/promotions?employee=${r.employeeId}`}>Assess {r.name.split(' ')[0]}</Link>
                  </div>
                  <p className="small muted" style={{ marginTop: 'var(--space-2xs)' }}>Shown to the AI as {r.candidate}</p>
                </li>
              ))}
            </ol>
            <SentData>{result.anonymisedProfiles}</SentData>
          </div>
        </section>
      )}
    </div>
  );
}

// ---- History tab: every promotion recorded ----

function HistoryTab() {
  const { data, loading, error, reload } = useApi(() => api.promotions(), []);
  if (loading && !data) return <Loading rows={5} label="Loading promotion history" />;
  if (error) return <ErrorState error={error} onRetry={reload} />;
  if (data.length === 0) return <EmptyState icon={History} title="No promotions yet" message="Promotions you record appear here." />;
  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr><th>Date</th><th>Employee</th><th>Change</th><th className="num">Old salary</th><th className="num">New salary</th><th>Note</th></tr>
        </thead>
        <tbody>
          {data.map((p) => (
            <tr key={p.id}>
              <td className="nowrap"><span className="mono">{formatDate(p.date)}</span></td>
              <td><Link to={`/employees/${p.employeeId}`}>{p.name}</Link> <span className="mono muted">{p.employeeId}</span></td>
              <td className="nowrap"><span className="mono">{p.fromGrade}</span> to <span className="mono">{p.toGrade}</span></td>
              <td className="num">{formatRM(p.oldSalary)}</td>
              <td className="num">{formatRM(p.newSalary)}</td>
              <td className="clip">{p.note}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
