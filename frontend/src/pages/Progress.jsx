import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api';
import { DeptLabel, ErrorState, Loading, Who, useApi } from '../components/ui';
import { ColumnChart, LineChart, SERIES } from '../components/Charts';
import { Delta, PeriodKeys } from '../components/Progress';
import { formatDate, rowLink } from '../utils';
import './Progress.css';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const monthLabel = (ym) => `${MONTHS[Number(ym.slice(5, 7)) - 1]} ${ym.slice(2, 4)}`;
const quarterLabel = (p) => `Q${p.slice(-1)} ${p.slice(2, 4)}`;   // "2026-Q3" -> "Q3 26"
const score = (v) => (v == null ? 'None' : v.toFixed(2));

const SORTS = {
  change: (a, b) => (b.change ?? -99) - (a.change ?? -99),
  score: (a, b) => (b.now ?? -1) - (a.now ?? -1),
  name: (a, b) => a.name.localeCompare(b.name),
};

export default function Progress() {
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const period = params.get('period') || 'month';
  const sort = params.get('sort') || 'change';
  const { data: fresh, loading, error, reload } = useApi(() => api.progress(period), [period]);

  // keep showing the previous period's numbers (dimmed) while the next one loads
  const [last, setLast] = useState(null);
  if (fresh && fresh !== last) setLast(fresh);
  const data = fresh || last;

  function setParam(key, value) {
    const next = new URLSearchParams(params);
    next.set(key, value);
    setParams(next, { replace: true });
  }

  if (error) return <div className="page"><ErrorState error={error} onRetry={reload} /></div>;
  if (!data) return <div className="page"><Loading rows={8} label="Loading progress" /></div>;

  const since = data.comparedWith;
  const metric = (key) => data.metrics.find((m) => m.key === key);
  const people = [...data.people].sort(SORTS[sort] || SORTS.change);
  const improved = data.people.filter((p) => p.change > 0).length;
  const declined = data.people.filter((p) => p.change < 0).length;

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Progress</h1>
          <p>How the company and each person are doing compared with an earlier point in time.</p>
        </div>
      </header>

      <div className="filter-row">
        <PeriodKeys value={period} onChange={(p) => setParam('period', p)} />
        <span className="small muted">Today vs {formatDate(since)}</span>
      </div>

      <div className={loading ? 'is-refreshing' : undefined}>
        <div className="stats stats--3">
          {['averageScore', 'headcount', 'reviewsCompleted', 'unplannedLeave', 'leaveDays', 'promotions'].map((key) => {
            const m = metric(key);
            const isScore = key === 'averageScore';
            const windowed = !['averageScore', 'headcount'].includes(key);
            return (
              <div className="stat" key={key}>
                <div className="stat-label">{m.label}</div>
                <div className="stat-sub">{windowed ? `In the ${periodWord(period)}` : `As of today`}</div>
                <div className="stat-figure">
                  {m.now == null ? 'None' : isScore ? m.now.toFixed(2) : m.now}
                  {m.unit && <small>{m.unit}</small>}
                </div>
                <div className="stat-note">
                  <Delta change={m.change} higherIsBetter={m.higherIsBetter} digits={isScore ? 2 : 0} />
                  <span className="muted"> {windowed ? `vs ${previousWord(period)}` : `vs ${formatDate(since)}`}</span>
                </div>
              </div>
            );
          })}
        </div>

        <div className="cols section">
          <section aria-labelledby="trend-h">
            <div className="section-head">
              <h2 id="trend-h">Average performance score</h2>
              <p>Per quarter, out of 5</p>
            </div>
            <LineChart
              label="Average review score per quarter for the last 8 quarters"
              labels={data.scoreTrend.map((t) => quarterLabel(t.period))}
              series={[{ name: 'Company average', color: SERIES[0], values: data.scoreTrend.map((t) => t.average) }]}
              min={3} max={5} ticks={[3, 3.5, 4, 4.5, 5]} format={(v) => v.toFixed(v % 1 ? 2 : 0)} />
          </section>

          <section aria-labelledby="leave-trend-h">
            <div className="section-head">
              <h2 id="leave-trend-h">Leave taken</h2>
              <p>Working days per month</p>
            </div>
            <ColumnChart
              label="Planned and unplanned leave days per month for the last 12 months"
              labels={data.leaveTrend.map((t) => monthLabel(t.month))}
              series={[
                { name: 'Planned (annual)', color: SERIES[0], values: data.leaveTrend.map((t) => t.planned) },
                { name: 'Unplanned (medical, emergency)', color: SERIES[1], values: data.leaveTrend.map((t) => t.unplanned) },
              ]}
              unit=" days" />
          </section>
        </div>

        <section className="section" aria-labelledby="dept-h">
          <div className="section-head">
            <h2 id="dept-h">By department</h2>
            <p>Average of each person's latest review</p>
          </div>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr><th>Department</th><th className="num">Now</th><th className="num">{formatDate(since)}</th><th>Change</th></tr>
              </thead>
              <tbody>
                {data.departments.map((d) => (
                  <tr key={d.department}>
                    <td><DeptLabel department={d.department} /></td>
                    <td className="num">{score(d.now)}</td>
                    <td className="num">{score(d.then)}</td>
                    <td><Delta change={d.change} digits={2} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="section" aria-labelledby="people-h">
          <div className="section-head">
            <h2 id="people-h">Each person</h2>
            <p>{improved} improved, {declined} declined since {formatDate(since)}. Click a person for their own charts.</p>
          </div>
          <div className="sort-row">
            <label htmlFor="people-sort" className="small muted">Sort by</label>
            <select id="people-sort" className="select select--sm" value={sort} onChange={(e) => setParam('sort', e.target.value)}>
              <option value="change">Biggest improvement</option>
              <option value="score">Highest score now</option>
              <option value="name">Name</option>
            </select>
          </div>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Employee</th><th className="num">Score now</th><th>Change</th>
                  <th className="num">Leave days</th><th>vs {previousWord(period)}</th>
                </tr>
              </thead>
              <tbody>
                {people.map((p) => (
                  <tr key={p.id} {...rowLink(navigate, `/employees/${p.id}?progress=${period}`)}>
                    <td><Who name={p.name} meta={[<DeptLabel key="dept" department={p.department} />, p.gradeCode]} /></td>
                    <td className="num">{score(p.now)}</td>
                    <td><Delta change={p.change} digits={2} /></td>
                    <td className="num">{p.leaveDays}</td>
                    <td><Delta change={p.leaveDays - p.leaveDaysBefore} higherIsBetter={false} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </div>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export function periodWord(period) {
  return { week: 'last 7 days', month: 'last month', year: 'last 12 months' }[period];
}

// eslint-disable-next-line react-refresh/only-export-components
export function previousWord(period) {
  return { week: 'the week before', month: 'the month before', year: 'the year before' }[period];
}
