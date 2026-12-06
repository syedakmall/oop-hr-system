import { Link } from 'react-router-dom';
import { ArrowRight, CalendarDays, ChartLine, BriefcaseBusiness } from 'lucide-react';
import EmployeePage from '../components/EmployeePage';
import ChatRail from '../components/ChatRail';
import { DeptLabel, TypeTag, EmptyState, useApi } from '../components/ui';
import { formatDate } from '../utils';
import { api } from '../api';

// Small chart of the last 8 overall scores (null = no review)
function ReviewTrend({ points }) {
  if (!points?.some((p) => p.overall != null)) return null;
  const x = (i) => 6 + (i * 138) / Math.max(1, points.length - 1);
  const y = (score) => 55 - (score - 1) * 12;
  // start a new line segment after each gap
  const path = points
    .map((p, i) => (p.overall == null ? '' : `${i && points[i - 1].overall != null ? 'L' : 'M'}${x(i)} ${y(p.overall)}`))
    .join(' ');

  return (
    <figure className="employee-spark">
      <svg viewBox="0 0 150 62" role="img" aria-label="Personal overall review scores for the last eight quarters">
        <path d="M5 56H145" className="spark-base" />
        <path d={path} className="spark-line" />
        {points.map((p, i) => p.overall != null && (
          <circle key={p.period} cx={x(i)} cy={y(p.overall)} r="3"><title>{p.period}: {p.overall} / 5</title></circle>
        ))}
      </svg>
      <figcaption>Eight-quarter trend</figcaption>
    </figure>
  );
}

function LeaveHistory({ rows }) {
  if (!rows.length) return <EmptyState title="No leave recorded yet" />;
  return (
    <div className="table-wrap" tabIndex={0} role="region" aria-label="Personal leave history">
      <table className="table">
        <thead>
          <tr><th>Leave type</th><th>Start date</th><th>End date</th><th className="num">Days</th></tr>
        </thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={i}>
              <td>{r.type}</td>
              <td>{formatDate(r.startDate)}</td>
              <td>{formatDate(r.endDate)}</td>
              <td className="num">{r.days}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="small muted leave-day-note">Days count Monday to Friday, including the start and end dates.</p>
    </div>
  );
}

function Overview({ data }) {
  const balance = data.leaveBalance;
  const review = data.latestReview;

  return (
    <>
      <div className="employee-bento">
        <header className="employee-banner welcome-banner">
          <div className="welcome-art" aria-hidden="true"><i /><b /></div>
          <div className="welcome-copy">
            <h1>Welcome, {data.name}</h1>
            <p>{data.position}</p>
          </div>
        </header>

        <section className="employee-card employee-profile">
          <h2><BriefcaseBusiness />Employment details</h2>
          <dl className="employee-facts">
            <div><dt>Department</dt><dd><DeptLabel department={data.department} /></dd></div>
            <div><dt>Employee type</dt><dd><TypeTag employee={{ typeLabel: data.employeeTypeLabel }} /></dd></div>
            <div><dt>Grade</dt><dd>G{data.grade}</dd></div>
            <div><dt>Employee ID</dt><dd>{data.employeeId}</dd></div>
            <div><dt>Joined</dt><dd>{formatDate(data.joinDate)}</dd></div>
            <div><dt>Tenure</dt><dd>{data.tenureMonths} months</dd></div>
          </dl>
        </section>

        <section className="employee-card employee-leave">
          <h2><CalendarDays />Annual leave</h2>
          <p className="employee-figure">{balance.remaining} <small>days available</small></p>
          <progress aria-label="Annual leave remaining" max={balance.entitlement || 1} value={balance.remaining} />
          <p className="muted small">{balance.annualUsed} of {balance.entitlement} days used in {balance.year}</p>
        </section>

        <section className="employee-card employee-review">
          <h2><ChartLine />Latest review</h2>
          {review ? (
            <div className="employee-review-row">
              <div>
                <p className="employee-figure">{review.overall ?? 'Unrecorded'} <small>/ 5</small></p>
                <p className="muted small">{review.period} · {formatDate(review.reviewDate)}</p>
              </div>
              <ReviewTrend points={data.reviewTrend} />
            </div>
          ) : (
            <p>No quarterly review has been recorded yet.</p>
          )}
          <Link className="employee-link" to="/employee/performance">View my performance <ArrowRight size={16} /></Link>
        </section>
      </div>

      <section className="employee-card employee-leave-history">
        <h2>Leave history</h2>
        <LeaveHistory rows={data.leaveHistory} />
      </section>
    </>
  );
}

// Chat about the employee's own record
function MyRecordChat() {
  const { data: me } = useApi(api.myOverview, []);
  return (
    <ChatRail
      name={me?.name || ''}
      role={me ? `${me.position} · ${me.employeeId}` : ''}
      meta={me && <><DeptLabel department={me.department} /><TypeTag employee={{ typeLabel: me.employeeTypeLabel }} /></>}
      title="Ask about my record"
      placeholder="Write a question"
      suggestions={['How many leave days do I have?', 'When can I get promoted?', 'How did my last review go?']}
      privacy="Answers come only from your own record. Your name and ID are never sent to the AI."
      ask={async (q) => {
        const r = await api.myRecordAsk(q);
        return { text: r.answer, details: r.facts.join('\n') };
      }}
    />
  );
}

export default function EmployeeOverview() {
  return (
    <div className="with-rail">
      <EmployeePage title="Overview" load={api.myOverview}>{(data) => <Overview data={data} />}</EmployeePage>
      <MyRecordChat />
    </div>
  );
}
