import { Link, useNavigate } from 'react-router-dom';
import { TrendingUp } from 'lucide-react';
import { api } from '../api';
import { DeptLabel, EmptyState, ErrorState, Loading, TypeTag, Who, deptClass, useApi } from '../components/ui';
import { formatDate, formatRM, rowLink } from '../utils';
import './Dashboard.css';

function Stat({ label, figure, unit, note }) {
  return (
    <div className="stat">
      <div className="stat-label">{label}</div>
      <div className="stat-figure">{figure}{unit && <small>{unit}</small>}</div>
      {note && <div className="stat-note">{note}</div>}
    </div>
  );
}

export default function Dashboard() {
  const navigate = useNavigate();
  const { data, loading, error, reload } = useApi(() => api.dashboard(), []);

  if (loading && !data) return <div className="page"><Loading rows={8} label="Loading dashboard" /></div>;
  if (error) return <div className="page"><ErrorState error={error} onRetry={reload} /></div>;

  const { totals } = data;
  const maxHeadcount = Math.max(1, ...data.headcountByDepartment.map((d) => d.count));
  const today = new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Dashboard</h1>
          <p>Overview of your workforce and promotion pipeline.</p>
        </div>
      </header>

      <div className="stats">
        <Stat label="Active employees" figure={totals.active} note={`${totals.inactive} inactive`} />
        <Stat label="Eligible for promotion" figure={totals.eligible} note="Meet every promotion rule today" />
        <Stat label="On leave today" figure={totals.onLeaveToday} note={today} />
        <Stat label="Average review score" figure={totals.averageScore.toFixed(2)} unit="/ 5"
          note={`${totals.reviewsDue} review(s) still due for ${totals.reviewPeriod}`} />
      </div>

      <div className="cols cols--lead section">
        <section aria-labelledby="eligible-h">
          <div className="section-head">
            <h2 id="eligible-h">Eligible for promotion</h2>
            <p>Passed every rule, ready for your review</p>
          </div>
          {data.eligibleEmployees.length === 0 ? (
            <EmptyState title="Nobody is eligible right now"
              message="Employees appear here once they pass every promotion rule." />
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr><th>Employee</th><th>Type</th><th className="hide-narrow">Grade</th><th>Readiness</th></tr>
                </thead>
                <tbody>
                  {data.eligibleEmployees.map((e) => (
                    <tr key={e.id} {...rowLink(navigate, `/promotions?employee=${e.id}`)}>
                      <td><Who name={e.name} meta={[<DeptLabel key="dept" department={e.department} />, <span key="grade" className="mono show-narrow">{e.gradeCode}</span>]} /></td>
                      <td>
                        <TypeTag employee={e} />
                      </td>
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

        <div className="stack" style={{ gap: 'var(--space-2xl)' }}>
          <section aria-labelledby="dept-h">
            <div className="section-head">
              <h2 id="dept-h">Average score by department</h2>
              <p>Latest review, out of 5</p>
            </div>
            <div className="meters">
              {data.avgScoreByDepartment.map((d) => (
                <div className="meter-row" key={d.department}>
                  <span className="meter-label"><DeptLabel department={d.department} /></span>
                  <div className={`meter ${deptClass(d.department)}`}><span style={{ '--v': d.average / 5 }} /></div>
                  <span className="meter-value num">{d.reviewed ? d.average.toFixed(2) : 'None'}</span>
                </div>
              ))}
            </div>
          </section>

          <section aria-labelledby="head-h">
            <div className="section-head">
              <h2 id="head-h">Headcount</h2>
              <p>Active employees</p>
            </div>
            <div className="meters">
              {data.headcountByDepartment.map((d) => (
                <div className="meter-row" key={d.label}>
                  <span className="meter-label"><DeptLabel department={d.label} /></span>
                  <div className={`meter ${deptClass(d.label)}`}><span style={{ '--v': d.count / maxHeadcount }} /></div>
                  <span className="meter-value num">{d.count}</span>
                </div>
              ))}
            </div>
            <dl className="type-split">
              {data.headcountByType.map((t) => (
                <div key={t.label}>
                  <dt>{t.label}</dt>
                  <dd className="num">{t.count}</dd>
                </div>
              ))}
            </dl>
          </section>
        </div>
      </div>

      <section className="section" aria-labelledby="recent-h">
        <div className="section-head">
          <h2 id="recent-h">Recent promotions</h2>
          <Link to="/promotions?tab=history" className="small">View all promotions</Link>
        </div>
        {data.recentPromotions.length === 0 ? (
          <EmptyState icon={TrendingUp} title="No promotions yet" message="Promotions you record appear here." />
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr><th>Employee</th><th>Change</th><th className="num">New salary</th><th>Date</th><th>Note</th></tr>
              </thead>
              <tbody>
                {data.recentPromotions.map((p) => (
                  <tr key={p.id} {...rowLink(navigate, `/employees/${p.employeeId}`)}>
                    <td><Who name={p.name} meta={[<span key="id" className="mono">{p.employeeId}</span>]} /></td>
                    <td className="nowrap"><span className="mono">{p.fromGrade}</span> to <span className="mono">{p.toGrade}</span></td>
                    <td className="num">{formatRM(p.newSalary)}</td>
                    <td className="nowrap"><span className="mono">{formatDate(p.date)}</span></td>
                    <td className="clip">{p.note}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
