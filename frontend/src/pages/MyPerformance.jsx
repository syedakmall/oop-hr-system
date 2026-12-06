import { useState } from 'react';
import EmployeePage from '../components/EmployeePage';
import { LineChart } from '../components/Charts';
import { EmptyState } from '../components/ui';
import { api } from '../api';
import { formatDate } from '../utils';

const MEASURES = {
  overall: 'Overall',
  quality: 'Quality of work',
  delivery: 'Delivery',
  teamwork: 'Teamwork',
  quarterlyAttendanceScore: 'Quarterly attendance',
};

// "2026-Q3" -> "Q3 26"
const shortQuarter = (period) => `${period.slice(-2)} ${period.slice(2, 4)}`;

function ReviewTable({ reviews }) {
  return (
    <div className="table-wrap" tabIndex={0} role="region" aria-label="Quarterly review history">
      <table className="table">
        <thead>
          <tr>
            <th>Quarter</th>
            <th>Review date</th>
            {Object.entries(MEASURES).map(([key, label]) => <th className="num" key={key}>{label}</th>)}
          </tr>
        </thead>
        <tbody>
          {reviews.toReversed().map((r) => (
            <tr key={r.period}>
              <td>{r.period}</td>
              <td>{formatDate(r.reviewDate)}</td>
              {Object.keys(MEASURES).map((key) => <td key={key} className="num">{r[key] ?? 'Unrecorded'}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function Performance({ data }) {
  const [measure, setMeasure] = useState('overall');
  const reviews = data.reviews;
  const latest = reviews.at(-1);

  const header = (
    <header>
      <h1>My Performance</h1>
      <p className="employee-intro">Explore your quarterly scores and the reviews behind them.</p>
    </header>
  );

  if (!latest) {
    return (
      <>
        {header}
        <section className="employee-card">
          <EmptyState title="No quarterly reviews yet"
            message="Your scores and personal trend will appear here after your first recorded review." />
        </section>
      </>
    );
  }

  const periods = data.trendPeriods;
  const label = MEASURES[measure];
  const values = periods.map((p) => reviews.find((r) => r.period === p)?.[measure] ?? null);

  return (
    <>
      {header}
      <section className="employee-card employee-chart">
        <div className="employee-card-head">
          <div>
            <h2>Quarterly trend</h2>
            <p className="muted">Eight quarters ending {latest.period}</p>
          </div>
          <label className="employee-select">
            Measure
            <select className="input" value={measure} onChange={(e) => setMeasure(e.target.value)}>
              {Object.entries(MEASURES).map(([key, text]) => <option key={key} value={key}>{text}</option>)}
            </select>
          </label>
        </div>

        <div className="employee-summary">
          <div>
            <span>Latest {label.toLowerCase()} score</span>
            <strong>{latest[measure] ?? 'Unrecorded'} <small>/ 5</small></strong>
          </div>
          <div>
            <span>Reviewed</span>
            <b>{formatDate(latest.reviewDate)}</b>
          </div>
        </div>

        <p className="small muted chart-help" id="employee-chart-help">
          Select a quarter by hovering, tapping, or using the left and right arrow keys.
        </p>
        <LineChart detailLabels={periods} describedBy="employee-chart-help" labels={periods.map(shortQuarter)}
          series={[{ name: label, color: measure === 'overall' ? 'var(--portal-ocean)' : 'var(--portal-teal)', values }]}
          min={1} max={5} ticks={[1, 2, 3, 4, 5]} label={`My quarterly ${label.toLowerCase()} review scores`} />
        <p className="small muted">A gap means no score was recorded for that quarter.</p>
      </section>

      <section className="employee-card">
        <h2>Review history</h2>
        <p className="muted small">{data.attendanceLabel}. Daily attendance records are unavailable.</p>
        <p className="employee-scroll-hint small muted">Scroll across to see all review scores.</p>
        <ReviewTable reviews={reviews} />
      </section>
    </>
  );
}

export default function MyPerformance() {
  return (
    <EmployeePage title="My Performance" load={api.myPerformance}>
      {(data) => <Performance data={data} />}
    </EmployeePage>
  );
}
