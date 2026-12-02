import { Link } from 'react-router-dom';
import { CalendarDays } from 'lucide-react';
import { api } from '../api';
import Stat from '../components/Stat';
import ChatRail from '../components/ChatRail';
import { ColumnChart, LineChart, SERIES } from '../components/Charts';
import { DeptLabel, ErrorState, Loading, Who, deptClass, useApi } from '../components/ui';
import { formatDate } from '../utils';
import './Dashboard.css';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const monthLabel = (ym) => `${MONTHS[Number(ym.slice(5, 7)) - 1]} ${ym.slice(2, 4)}`;
const quarterLabel = (p) => `Q${p.slice(-1)} ${p.slice(2, 4)}`; // "2026-Q3" -> "Q3 26"

// "admin" -> "Admin"
function hello(name = 'there') {
  return name.charAt(0).toUpperCase() + name.slice(1);
}

export default function Dashboard({ name }) {
  // the dashboard figures, including the two trend charts
  const { data, loading, error, reload } = useApi(() => api.dashboard(), []);

  // the chat on the side: HR asks about their people in plain English
  const rail = (
    <ChatRail
      name={hello(name)}
      role="HR Manager"
      title="Ask about your people"
      placeholder="Write a question"
      suggestions={['Who in Engineering is ready for promotion?', 'Which interns have the best scores?', 'Who has served longest in Finance?']}
      privacy="Only your question is sent to the AI. The search itself runs on our own server."
      ask={async (q) => {
        const r = await api.aiAsk(q);
        const count = r.total === 1 ? '1 person matches.' : `${r.total} people match.`;
        return { text: `${r.explanation} ${count}`, people: r.results.slice(0, 8) };
      }}
    />
  );

  if (loading && !data) return <div className="with-rail"><div className="page"><Loading rows={8} label="Loading dashboard" /></div>{rail}</div>;
  if (error) return <div className="with-rail"><div className="page"><ErrorState error={error} onRetry={reload} /></div>{rail}</div>;

  const { totals } = data;
  const maxHeadcount = Math.max(1, ...data.headcountByDepartment.map((d) => d.count));
  const today = new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });
  const date = new Date().toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });

  return (
    <div className="with-rail">
      <div className="page">
        <header className="page-head">
          <div>
            <h1>Hello, {hello(name)}</h1>
            <p>Here is how your people and the promotion pipeline are doing.</p>
          </div>
          <div className="date-chip">
            <span>{date}</span>
            <span className="date-chip-icon"><CalendarDays size={18} aria-hidden="true" /></span>
          </div>
        </header>

        <div className="stats">
          <Stat label="Active employees" figure={totals.active} note={`${totals.inactive} inactive`} />
          <Stat label="Eligible for promotion" figure={totals.eligible}
            note={<Link to="/promotions?tab=ready">See who in Promotion Centre</Link>} />
          <Stat label="On leave today" figure={totals.onLeaveToday} note={today} />
          <Stat label="Average review score" figure={totals.averageScore.toFixed(2)} unit="/ 5"
            note={`${totals.reviewsDue} ${totals.reviewsDue === 1 ? 'review' : 'reviews'} due for ${totals.reviewPeriod}`} />
        </div>

        <section className="section" aria-labelledby="trend-h">
          <div className="section-head">
            <div>
              <h2 id="trend-h">Performance</h2>
              <p className="small muted">Company average review score per quarter, out of 5</p>
            </div>
          </div>
          <LineChart
            label="Company average review score per quarter for the last 8 quarters"
            labels={data.scoreTrend.map((t) => quarterLabel(t.period))}
            series={[{ name: 'Company average', color: SERIES[0], values: data.scoreTrend.map((t) => t.average) }]}
            min={3} max={5} ticks={[3, 3.5, 4, 4.5, 5]} format={(v) => v.toFixed(v % 1 ? 2 : 0)} />
        </section>

        <div className="cols section">
          <section aria-labelledby="leave-h">
            <div className="section-head">
              <h2 id="leave-h">Leave taken</h2>
              <p className="small muted">Working days per month</p>
            </div>
            <ColumnChart
              label="Planned and unplanned leave days per month for the last 12 months"
              labels={data.leaveTrend.map((t) => monthLabel(t.month))}
              series={[
                { name: 'Planned', color: SERIES[0], values: data.leaveTrend.map((t) => t.planned) },
                { name: 'Unplanned', color: SERIES[1], values: data.leaveTrend.map((t) => t.unplanned) },
              ]}
              totals={data.leaveTrend.map((t) => t.total)}
              unit=" days" />
          </section>

          <section aria-labelledby="dept-h">
            <div className="section-head">
              <h2 id="dept-h">Score by department</h2>
              <p className="small muted">Latest review, out of 5</p>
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
        </div>

        <div className="cols section">
          <section aria-labelledby="head-h">
            <div className="section-head">
              <h2 id="head-h">Headcount</h2>
              <p className="small muted">Active employees</p>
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

          <section aria-labelledby="recent-h">
            <div className="section-head">
              <h2 id="recent-h">Recent promotions</h2>
              <Link to="/promotions?tab=history" className="small">View all</Link>
            </div>
            {data.recentPromotions.length === 0 ? <p className="muted">No promotions yet</p> : (
              <ul className="recent-list">
                {data.recentPromotions.map((p) => (
                  <li key={p.id}>
                    <Link to={`/employees/${p.employeeId}`}>
                      <Who name={p.name} meta={[<span key="d" className="mono">{formatDate(p.date)}</span>]} />
                      <span className="recent-change mono">{p.fromGrade} → {p.toGrade}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      </div>
      {rail}
    </div>
  );
}
