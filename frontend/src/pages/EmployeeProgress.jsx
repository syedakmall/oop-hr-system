import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api } from '../api';
import { ErrorState, Loading, useApi } from '../components/ui';
import { LineChart, SERIES } from '../components/Charts';
import { Delta, PeriodKeys } from '../components/Progress';
import { formatDate } from '../utils';
import { previousWord } from './Progress';

const quarterLabel = (p) => `Q${p.slice(-1)} ${p.slice(2, 4)}`;
const score = (v) => (v == null ? 'None' : v.toFixed(2));

/** "Progress" section on the employee page: this person now vs one week / month / year ago. */
export default function EmployeeProgress({ employeeId, name }) {
  const [params, setParams] = useSearchParams();
  const period = params.get('progress') || 'month';
  const { data: fresh, error, loading, reload } = useApi(() => api.personProgress(employeeId, period), [employeeId, period]);
  const [last, setLast] = useState(null);
  if (fresh && fresh !== last) setLast(fresh);
  const data = fresh || (last?.employeeId === employeeId ? last : null);

  function choose(p) {
    const next = new URLSearchParams(params);
    next.set('progress', p);
    setParams(next, { replace: true });
  }

  let body;
  if (error) body = <ErrorState error={error} onRetry={reload} />;
  else if (!data) body = <Loading rows={4} label="Loading progress" />;
  else {
    // line the person's reviews up with the company's 8 quarters
    const periods = data.companyTrend.map((t) => t.period);
    const mine = periods.map((p) => data.history.find((h) => h.period === p)?.score ?? null);
    const firstName = name.split(' ')[0];

    body = (
      <div className={loading ? 'is-refreshing' : undefined}>
        <dl className="mini-stats">
          <div>
            <dt>Latest review score</dt>
            <dd>{score(data.score.now)}<small> / 5</small></dd>
            <dd className="mini-note"><Delta change={data.score.change} digits={2} since={data.comparedWith} /></dd>
          </div>
          <div>
            <dt>Leave days, this period</dt>
            <dd>{data.leave.now}</dd>
            <dd className="mini-note"><Delta change={data.leave.now - data.leave.before} higherIsBetter={false} /> <span className="muted">vs {previousWord(period)}</span></dd>
          </div>
          <div>
            <dt>Unplanned leave days</dt>
            <dd>{data.leave.unplannedNow}</dd>
            <dd className="mini-note"><Delta change={data.leave.unplannedNow - data.leave.unplannedBefore} higherIsBetter={false} /> <span className="muted">vs {previousWord(period)}</span></dd>
          </div>
        </dl>

        <LineChart
          label={`${firstName}'s review score per quarter compared with the company average`}
          labels={periods.map(quarterLabel)}
          series={[
            { name: firstName, color: SERIES[0], values: mine },
            { name: 'Company average', color: SERIES[1], values: data.companyTrend.map((t) => t.average) },
          ]}
          min={1} max={5} ticks={[1, 2, 3, 4, 5]} format={(v) => v.toFixed(v % 1 ? 2 : 0)} />

        <div className="table-wrap" style={{ marginTop: 'var(--space-md)' }}>
          <table className="table">
            <thead>
              <tr><th>Area</th><th className="num">Now</th><th className="num">{formatDate(data.comparedWith)}</th><th>Change</th></tr>
            </thead>
            <tbody>
              {data.kpis.map((k) => (
                <tr key={k.name}>
                  <td>{k.name}</td>
                  <td className="num">{k.now ?? 'None'}</td>
                  <td className="num">{k.then ?? 'None'}</td>
                  <td><Delta change={k.change} /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    );
  }

  return (
    <section aria-labelledby="progress-h">
      <div className="section-head">
        <h2 id="progress-h">Progress</h2>
        <PeriodKeys value={period} onChange={choose} />
      </div>
      {body}
    </section>
  );
}
