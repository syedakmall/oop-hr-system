import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft, CalendarDays, ClipboardCheck, IdCard, LayoutGrid,
  Pencil, SquarePen, TrendingUp, UserCheck, UserX,
} from 'lucide-react';
import { api } from '../api';
import AccountAccess from '../components/AccountAccess';
import ReviewForm from '../components/ReviewForm';
import Stat from '../components/Stat';
import { DeptLabel, ErrorState, LeaveTag, Loading, Modal, ScorePill, TypeTag, useApi } from '../components/ui';
import { useToast } from '../components/Toast';
import { formatDate, formatRM } from '../utils';
import EmployeeForm from './EmployeeForm';
import './EmployeeDetail.css';

// How many rows a history list shows before "Show all".
const SHORT_LIST = 4;

// The three tabs of the employee page.
const TABS = [
  { key: 'overview', label: 'Overview', icon: LayoutGrid },
  { key: 'performance', label: 'Performance', icon: ClipboardCheck },
  { key: 'leave', label: 'Leave', icon: CalendarDays },
];

// One label/value row
function Row({ label, children, stacked }) {
  return (
    <div className={stacked ? 'is-stacked' : undefined}>
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

// A white card with an icon and title on top.
function Card({ icon: Icon, title, id, action, children, flush }) {
  return (
    <section className="card" aria-labelledby={id}>
      <div className="card-head">
        <h2 id={id}><Icon size={18} aria-hidden="true" /> {title}</h2>
        {action}
      </div>
      <div className={flush ? undefined : 'card-body'}>{children}</div>
    </section>
  );
}

// "3 Aug to 6 Aug 2026", or just one date for a single day.
function dateRange(start, end) {
  const a = formatDate(start);
  const b = formatDate(end);
  if (start === end) return a;
  if (start.slice(0, 4) === end.slice(0, 4)) return `${a.replace(/ \d{4}$/, '')} to ${b}`;
  return `${a} to ${b}`;
}

// 30 -> "2 yr 6 mo" (Java counts the months)
function monthsText(months) {
  const years = Math.floor(months / 12);
  const rest = months % 12;
  if (years === 0) return `${rest} mo`;
  return rest ? `${years} yr ${rest} mo` : `${years} yr`;
}

// "Show all 8" / "Show latest 4" under a long list.
function ShowAll({ total, open, onToggle }) {
  if (total <= SHORT_LIST) return null;
  return (
    <div className="card-foot">
      <button type="button" className="btn btn--quiet btn--sm" aria-expanded={open} onClick={onToggle}>
        {open ? `Show latest ${SHORT_LIST}` : `Show all ${total}`}
      </button>
    </div>
  );
}

// The four figures that matter most, in one row under the name.
function SummaryStats({ e, reviews }) {
  const latest = reviews[0]; // newest first
  const intern = e.type === 'INTERN';
  return (
    <div className="stats file-stats">
      <Stat label="Latest score" figure={latest ? latest.overall.toFixed(2) : 'None'} unit={latest && '/ 5'}
        note={latest ? `Review ${latest.period}` : 'No reviews yet'} />
      <Stat label="Leave left" figure={e.leaveBalance.remaining} unit={`of ${e.leaveBalance.entitlement} days`}
        note={`${e.leaveBalance.annualUsed} used this year`} />
      <Stat label="Monthly pay" figure={formatRM(e.monthlyPay)} note={e.typeLabel} />
      <Stat label={intern ? 'Internship' : `At ${e.gradeCode}`} figure={monthsText(e.monthsAtGrade)}
        note={`Since ${formatDate(e.gradeStartDate)}`} />
    </div>
  );
}

// One employee's record for HR, with tabs kept in the URL (?tab=...)
export default function EmployeeDetail() {
  const { id } = useParams();
  const toast = useToast();
  const [search, setSearch] = useSearchParams();
  const tab = TABS.some((t) => t.key === search.get('tab')) ? search.get('tab') : 'overview';
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [reviewing, setReviewing] = useState(false);
  const [allReviews, setAllReviews] = useState(false);
  const [allLeave, setAllLeave] = useState(false);
  const { data, loading, error, reload } = useApi(
    () => Promise.all([api.employee(id), api.reviews(id), api.leave(id), api.promotions(id), api.salaryRanges()]),
    [id],
  );

  function openTab(key) {
    const next = new URLSearchParams(search);
    if (key === 'overview') next.delete('tab'); else next.set('tab', key);
    setSearch(next, { replace: true });
  }

  const back = <Link to="/employees" className="back"><ArrowLeft size={16} aria-hidden="true" /> Employees</Link>;

  if (loading && !data) return <div className="page">{back}<Loading rows={8} label="Loading employee" /></div>;
  if (error) return <div className="page">{back}<ErrorState error={error} onRetry={reload} /></div>;

  const [e, reviews, leave, promotions, salaryRanges] = data;
  const extraLabel = e.type === 'FULL_TIME' ? null : e.type === 'CONTRACT' ? 'Contract ends' : 'University';
  const extraValue = e.type === 'CONTRACT' ? formatDate(e.contractEndDate) : e.university;
  const balance = e.leaveBalance;
  const shownReviews = allReviews ? reviews : reviews.slice(0, SHORT_LIST);
  const shownLeave = allLeave ? leave : leave.slice(0, SHORT_LIST);

  async function toggleActive() {
    try {
      await (e.active ? api.deactivate(e.id) : api.activate(e.id));
      toast.success(e.active ? 'Employee deactivated' : 'Employee re-activated', e.name);
      setConfirming(false);
      reload();
    } catch (err) {
      toast.error(err);
    }
  }

  return (
    <div className="page file">
      {back}

      <header className="file-head">
        <div className="file-title">
          <p className="file-kicker">{e.position} <span aria-hidden="true">·</span> <span className="mono">{e.id}</span></p>
          <h1>{e.name}</h1>
          <p className="file-meta">
            <DeptLabel department={e.department} />
            <TypeTag employee={e} />
            <span className="mono">{e.gradeCode}</span>
            {!e.active && <span className="tag tag--off">Inactive</span>}
          </p>
        </div>
        <div className="file-actions">
          <button type="button" className="btn btn--outline" onClick={() => setEditing(true)}>
            <Pencil size={16} aria-hidden="true" /> Edit
          </button>
          <button type="button" className="btn btn--outline" onClick={() => setConfirming(true)}>
            {e.active
              ? <><UserX size={16} aria-hidden="true" /> Deactivate</>
              : <><UserCheck size={16} aria-hidden="true" /> Re-activate</>}
          </button>
          {e.active && (
            <button type="button" className="btn btn--outline" onClick={() => setReviewing(true)}>
              <SquarePen size={16} aria-hidden="true" /> Add review
            </button>
          )}
          {e.active && (
            <Link to={`/promotions?employee=${e.id}`} className="btn btn--primary">
              <TrendingUp size={16} aria-hidden="true" /> Assess promotion
            </Link>
          )}
        </div>
      </header>

      <SummaryStats e={e} reviews={reviews} />

      {!e.active && (
        <div className="note note--quiet file-note">
          This employee is deactivated. Reviews, leave and promotions are blocked.
        </div>
      )}

      <div className="tabs file-tabs" role="tablist" aria-label="Employee record"
        onKeyDown={(ev) => {
          // left / right arrows move between tabs
          if (ev.key !== 'ArrowLeft' && ev.key !== 'ArrowRight') return;
          const i = TABS.findIndex((t) => t.key === tab);
          const next = TABS[(i + (ev.key === 'ArrowRight' ? 1 : TABS.length - 1)) % TABS.length].key;
          openTab(next);
          document.getElementById(`tab-${next}`)?.focus();
        }}>
        {TABS.map(({ key, label, icon: Icon }) => (
          <button key={key} type="button" role="tab" id={`tab-${key}`} aria-controls={`panel-${key}`}
            aria-selected={tab === key} tabIndex={tab === key ? 0 : -1} onClick={() => openTab(key)}>
            <Icon size={16} aria-hidden="true" /> {label}
          </button>
        ))}
      </div>

      <div className="file-panel" role="tabpanel" id={`panel-${tab}`} aria-labelledby={`tab-${tab}`}>
        {tab === 'overview' && (
          <div className="file-grid">
            <Card icon={IdCard} title="Profile" id="profile-h">
              <dl className="record record--compact">
                <Row label="Email" stacked>{e.email}</Row>
                <Row label="Joined"><span className="mono">{formatDate(e.joinDate)}</span></Row>
                <Row label={`At ${e.gradeCode} since`}><span className="mono">{formatDate(e.gradeStartDate)}</span></Row>
                {extraLabel && <Row label={extraLabel}>{extraValue || 'Not set'}</Row>}
                {e.type === 'FULL_TIME' && (
                  <Row label="Pay breakdown"><span className="num">{formatRM(e.salary)} + {formatRM(e.allowance)} allowance</span></Row>
                )}
              </dl>
            </Card>
            <AccountAccess key={JSON.stringify([e.id, e.active, e.email])} employeeId={e.id} />
          </div>
        )}

        {tab === 'performance' && (
          <>
            <Card icon={ClipboardCheck} title="Review history" id="reviews-h" flush
              action={e.active && <button type="button" className="btn btn--outline btn--sm" onClick={() => setReviewing(true)}>Add review</button>}>
              {reviews.length === 0 ? <p className="file-empty">No reviews yet</p> : (
                <>
                  {reviews[0].comment && (
                    <blockquote className="file-quote">
                      <p>{reviews[0].comment}</p>
                      <cite>Latest comment, <span className="mono">{reviews[0].period}</span></cite>
                    </blockquote>
                  )}
                  <div className="table-wrap">
                    <table className="table">
                      <thead>
                        <tr>
                          <th>Period</th><th className="num">Quality</th><th className="num">Delivery</th>
                          <th className="num">Teamwork</th><th className="num">Attendance</th><th className="num">Overall</th>
                        </tr>
                      </thead>
                      <tbody>
                        {shownReviews.map((r) => (
                          <tr key={r.id} title={r.comment}>
                            <td className="nowrap"><span className="mono">{r.period}</span></td>
                            <td className="num">{r.quality}</td><td className="num">{r.delivery}</td>
                            <td className="num">{r.teamwork}</td><td className="num">{r.attendance}</td>
                            <td className="num"><ScorePill score={r.overall} meets={r.meetsTarget} /></td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <ShowAll total={reviews.length} open={allReviews} onToggle={() => setAllReviews(!allReviews)} />
                </>
              )}
            </Card>

            <Card icon={TrendingUp} title="Promotion history" id="promo-h" flush>
              {promotions.length === 0 ? <p className="file-empty">No promotions yet</p> : (
                <div className="table-wrap">
                  <table className="table">
                    <thead><tr><th>Date</th><th>Change</th><th className="num">New salary</th><th>Note</th></tr></thead>
                    <tbody>
                      {promotions.map((p) => (
                        <tr key={p.id}>
                          <td className="nowrap"><span className="mono">{formatDate(p.date)}</span></td>
                          <td className="nowrap"><span className="mono">{p.fromGrade}</span> to <span className="mono">{p.toGrade}</span></td>
                          <td className="num">{formatRM(p.newSalary)}</td>
                          <td className="clip">{p.note}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>
          </>
        )}

        {tab === 'leave' && (
          <div className="file-grid file-grid--side">
            <Card icon={CalendarDays} title={`Leave in ${balance.year}`} id="leave-bal-h">
              <div className="leave-left">
                <b className="num">{balance.remaining}</b> <span className="muted">of {balance.entitlement} annual days left</span>
              </div>
              <div className="meter" role="img" aria-label={`${balance.annualUsed} of ${balance.entitlement} annual days used`}>
                <span style={{ '--v': balance.entitlement ? balance.annualUsed / balance.entitlement : 0 }} />
              </div>
              <dl className="record record--compact" style={{ marginTop: 'var(--space-sm)' }}>
                <Row label="Annual used"><span className="num">{balance.annualUsed} days</span></Row>
                <Row label="Medical"><span className="num">{balance.medicalUsed} days</span></Row>
                <Row label="Emergency"><span className="num">{balance.emergencyUsed} days</span></Row>
              </dl>
            </Card>

            <Card icon={CalendarDays} title="Leave history" id="leave-h" flush>
              {leave.length === 0 ? <p className="file-empty">No leave recorded</p> : (
                <>
                  <div className="table-wrap">
                    <table className="table">
                      <thead><tr><th>Type</th><th>Dates</th><th className="num">Days</th><th>Reason</th></tr></thead>
                      <tbody>
                        {shownLeave.map((l) => (
                          <tr key={l.id}>
                            <td><LeaveTag type={l.type} /></td>
                            <td className="nowrap"><span className="mono">{dateRange(l.startDate, l.endDate)}</span></td>
                            <td className="num">{l.days}</td>
                            <td className="clip" title={l.reason}>{l.reason || 'None given'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <ShowAll total={leave.length} open={allLeave} onToggle={() => setAllLeave(!allLeave)} />
                </>
              )}
            </Card>
          </div>
        )}
      </div>

      {editing && (
        <EmployeeForm employee={e} salaryRanges={salaryRanges} onClose={() => setEditing(false)}
          onSaved={() => { setEditing(false); reload(); }} />
      )}

      {reviewing && (
        <Modal title={`Review ${e.name}`} onClose={() => setReviewing(false)}>
          <ReviewForm employee={e} onSaved={() => { setReviewing(false); openTab('performance'); reload(); }} />
        </Modal>
      )}

      {confirming && (
        <Modal narrow title={e.active ? 'Deactivate employee?' : 'Re-activate employee?'} onClose={() => setConfirming(false)}
          footer={
            <>
              <button type="button" className="btn btn--quiet" onClick={() => setConfirming(false)}>Cancel</button>
              <button type="button" className="btn btn--primary" onClick={toggleActive}>
                {e.active ? 'Deactivate' : 'Re-activate'}
              </button>
            </>
          }>
          <p className="muted">
            {e.active
              ? `${e.name} will stay in the records, but can no longer receive reviews, leave or promotions.`
              : `${e.name} will be able to receive reviews, leave and promotions again.`}
          </p>
        </Modal>
      )}
    </div>
  );
}
