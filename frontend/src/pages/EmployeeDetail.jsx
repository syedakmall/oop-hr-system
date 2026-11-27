import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Pencil, TrendingUp, UserCheck, UserX } from 'lucide-react';
import { api } from '../api';
import { DeptLabel, EmptyState, ErrorState, LeaveTag, Loading, Modal, ScorePill, StatusTag, TypeTag, Who, useApi } from '../components/ui';
import { useToast } from '../components/Toast';
import { formatDate, formatRM } from '../utils';
import EmployeeForm from './EmployeeForm';
import EmployeeProgress from './EmployeeProgress';

function Row({ label, children }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

/** Pay breakdown differs by type: mirrors calculateMonthlyPay() in the Java subclasses. */
function PaySection({ e }) {
  const rows =
    e.type === 'FULL_TIME' ? [['Base salary', e.salary], ['Fixed allowance', e.allowance]]
      : e.type === 'CONTRACT' ? [['Flat monthly rate', e.salary]]
        : [['Monthly stipend', e.salary]];
  return (
    <section aria-labelledby="pay-h">
      <div className="section-head"><h2 id="pay-h">Monthly pay</h2><TypeTag employee={e} /></div>
      <dl className="record">
        {rows.map(([label, value]) => <Row key={label} label={label}><span className="num">{formatRM(value)}</span></Row>)}
      </dl>
      <div className="record-total"><span>Total monthly pay</span><span>{formatRM(e.monthlyPay)}</span></div>
    </section>
  );
}

function LeaveSection({ balance }) {
  const used = balance.entitlement ? balance.annualUsed / balance.entitlement : 0;
  return (
    <section aria-labelledby="leave-bal-h">
      <div className="section-head"><h2 id="leave-bal-h">Leave balance {balance.year}</h2></div>
      <div className="row" style={{ justifyContent: 'space-between', padding: 'var(--space-sm) 0 var(--space-xs)' }}>
        <span className="muted">Annual leave left</span>
        <span><b className="num">{balance.remaining}</b> <span className="muted">of {balance.entitlement} days</span></span>
      </div>
      <div className="meter" role="img" aria-label={`${balance.annualUsed} of ${balance.entitlement} annual days used`}>
        <span style={{ '--v': used }} />
      </div>
      <dl className="record" style={{ marginTop: 'var(--space-xs)' }}>
        <Row label="Annual used"><span className="num">{balance.annualUsed} days</span></Row>
        <Row label="Medical"><span className="num">{balance.medicalUsed} days</span></Row>
        <Row label="Emergency"><span className="num">{balance.emergencyUsed} days</span></Row>
      </dl>
    </section>
  );
}

export default function EmployeeDetail() {
  const { id } = useParams();
  const toast = useToast();
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const { data, loading, error, reload } = useApi(
    () => Promise.all([api.employee(id), api.reviews(id), api.leave(id), api.promotions(id), api.grades()]),
    [id],
  );

  if (loading && !data) return <div className="page"><Loading rows={8} label="Loading employee" /></div>;
  if (error) {
    return (
      <div className="page">
        <Link to="/employees" className="back"><ArrowLeft size={16} aria-hidden="true" /> Employees</Link>
        <ErrorState error={error} onRetry={reload} />
      </div>
    );
  }

  const [e, reviews, leave, promotions, grades] = data;
  const extraLabel = e.type === 'FULL_TIME' ? null : e.type === 'CONTRACT' ? 'Contract ends' : 'University';
  const extraValue = e.type === 'CONTRACT' ? formatDate(e.contractEndDate) : e.university;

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
    <div className="page">
      <Link to="/employees" className="back"><ArrowLeft size={16} aria-hidden="true" /> Employees</Link>

      <header className="profile-head">
        <div>
          <Who large name={e.name} meta={[e.position, <DeptLabel key="dept" department={e.department} />]} />
          <div className="tags" style={{ marginLeft: 68 }}>
            <span className="tag mono">{e.id}</span>
            <TypeTag employee={e} />
            <span className="tag mono">{e.gradeCode}</span>
            <StatusTag active={e.active} />
          </div>
        </div>
        <div className="row row--wrap">
          {e.active && (
            <Link to={`/promotions?employee=${e.id}`} className="btn">
              <TrendingUp size={16} aria-hidden="true" /> Assess promotion
            </Link>
          )}
          <button type="button" className="btn" onClick={() => setEditing(true)}>
            <Pencil size={16} aria-hidden="true" /> Edit
          </button>
          <button type="button" className="btn" onClick={() => setConfirming(true)}>
            {e.active
              ? <><UserX size={16} aria-hidden="true" /> Deactivate</>
              : <><UserCheck size={16} aria-hidden="true" /> Re-activate</>}
          </button>
        </div>
      </header>

      {!e.active && (
        <div className="note note--quiet" style={{ marginBottom: 'var(--space-xl)' }}>
          This employee is deactivated. Reviews, leave and promotions are blocked.
        </div>
      )}

      <div className="cols cols--side">
        <div className="record-side">
          <section aria-labelledby="profile-h">
            <div className="section-head"><h2 id="profile-h">Profile</h2></div>
            <dl className="record">
              <Row label="Email">{e.email}</Row>
              <Row label="Joined"><span className="mono">{formatDate(e.joinDate)}</span></Row>
              <Row label={`At ${e.gradeCode} since`}><span className="mono">{formatDate(e.gradeStartDate)}</span></Row>
              <Row label="Annual leave entitlement">{e.annualLeaveEntitlement} days</Row>
              {extraLabel && <Row label={extraLabel}>{extraValue || 'Not set'}</Row>}
            </dl>
          </section>
          <PaySection e={e} />
          <LeaveSection balance={e.leaveBalance} />
        </div>

        <div className="stack" style={{ gap: 'var(--space-2xl)' }}>
          <EmployeeProgress employeeId={e.id} name={e.name} />

          <section aria-labelledby="reviews-h">
            <div className="section-head">
              <h2 id="reviews-h">Review history</h2>
              {e.active && <Link to={`/reviews?employee=${e.id}`} className="btn btn--sm">Add review</Link>}
            </div>
            {reviews.length === 0 ? <EmptyState title="No reviews yet" message="Quarterly reviews appear here once they are recorded." /> : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Period</th><th className="num">Quality</th><th className="num">Delivery</th>
                      <th className="num">Teamwork</th><th className="num">Attendance</th><th className="num">Overall</th>
                    </tr>
                  </thead>
                  <tbody>
                    {reviews.map((r) => (
                      <tr key={r.id} title={r.comment}>
                        <td className="nowrap"><span className="mono">{r.period}</span></td>
                        <td className="num">{r.quality}</td><td className="num">{r.delivery}</td>
                        <td className="num">{r.teamwork}</td><td className="num">{r.attendance}</td>
                        <td className="num"><ScorePill score={r.overall} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            {reviews[0]?.comment && (
              <p className="latest-comment"><span className="muted">Latest comment, {reviews[0].period}:</span> {reviews[0].comment}</p>
            )}
          </section>

          <section aria-labelledby="leave-h">
            <div className="section-head"><h2 id="leave-h">Leave history</h2></div>
            {leave.length === 0 ? <EmptyState title="No leave recorded" /> : (
              <div className="table-wrap">
                <table className="table">
                  <thead><tr><th>Type</th><th>Dates</th><th className="num">Days</th><th>Reason</th></tr></thead>
                  <tbody>
                    {leave.map((l) => (
                      <tr key={l.id}>
                        <td><LeaveTag type={l.type} /></td>
                        <td className="nowrap"><span className="mono">{formatDate(l.startDate)}</span> to <span className="mono">{formatDate(l.endDate)}</span></td>
                        <td className="num">{l.days}</td>
                        <td className="clip" title={l.reason}>{l.reason || 'None given'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section aria-labelledby="promo-h">
            <div className="section-head"><h2 id="promo-h">Promotion history</h2></div>
            {promotions.length === 0 ? <EmptyState title="No promotions yet" /> : (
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
          </section>
        </div>
      </div>

      {editing && (
        <EmployeeForm employee={e} grades={grades} onClose={() => setEditing(false)}
          onSaved={() => { setEditing(false); reload(); }} />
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
