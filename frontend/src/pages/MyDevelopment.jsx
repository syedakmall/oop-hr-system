import { CircleCheck, CircleDashed, Milestone, Route } from 'lucide-react';
import EmployeePage from '../components/EmployeePage';
import PromotionCoach from '../components/Coach';
import { EmptyState } from '../components/ui';
import { formatDate } from '../utils';
import { api } from '../api';

// Rewords a rule result for the employee
function employeeDetail(detail) {
  return detail
    .replace(/^Only (\d+) months at (G\d+), needs (\d+)$/, '$1 of $3 required months completed at $2')
    .replace(/^Only (\d+) months of contract service, needs (\d+)$/, '$1 of $2 required contract months completed')
    .replace(/^Only (\d+) month\(s\) of internship, needs (\d+)$/, '$1 of $2 required internship months completed')
    .replace(/^Promoted only (\d+) months ago, must wait (\d+) months$/, '$1 of $2 required months since your last promotion')
    .replace(/^Only (\d+) review\(s\) on record, needs at least (\d+)$/, '$1 of $2 required reviews recorded');
}

function GradeSteps({ data }) {
  const first = data.milestones[0];
  return (
    <ol className="grade-steps" aria-label="Career progression">
      {first && first.fromGrade !== data.currentGrade && (
        <li><span>Previous grade</span><strong>G{first.fromGrade}</strong></li>
      )}
      <li className="current-step">
        <span>Current grade</span>
        <strong>G{data.currentGrade}</strong>
        <small>{data.employmentType}</small>
      </li>
      {data.possibleGrade && (
        <li className="possible-step">
          <span>Potential next step</span>
          <strong>{data.possibleGrade}</strong>
          <small>{data.conversion ? 'Full-time conversion' : 'Subject to HR approval'}</small>
        </li>
      )}
    </ol>
  );
}

function Development({ data }) {
  return (
    <>
      <header>
        <h1>My Development</h1>
        <p className="employee-intro">Your career milestones and the criteria for your next step.</p>
      </header>

      <section className="employee-card employee-roadmap">
        <h2><Route />{data.conversion ? data.path : 'Career progression'}</h2>
        {data.currentGrade != null && <GradeSteps data={data} />}
        <p className="employee-guidance">{data.guidance}</p>
      </section>

      <PromotionCoach />

      <div className="employee-columns">
        <section className="employee-card">
          <h2>Promotion criteria</h2>
          <p className="muted small">
            {data.meetsCurrentCriteria ? 'All current criteria are met.' : 'See what is in place and what is still needed.'}
          </p>
          <ul className="employee-criteria">
            {data.criteria.map((c) => (
              <li key={c.rule}>
                {c.passed ? <CircleCheck className="met-icon" /> : <CircleDashed />}
                <div>
                  <h3>{c.rule.startsWith('Not already at G') ? 'Next grade availability' : c.rule}</h3>
                  <p className="muted">{employeeDetail(c.detail)}</p>
                </div>
                <span className={`tag ${c.passed ? 'tag--active' : 'tag--off'}`}>{c.passed ? 'Met' : 'Not yet met'}</span>
              </li>
            ))}
          </ul>
        </section>

        <div className="employee-stack">
          <section className="employee-card">
            <h2><Milestone />Career milestones</h2>
            {data.milestones.length ? (
              <ul className="employee-milestones">
                {data.milestones.map((m, i) => (
                  <li key={i}>
                    <strong>G{m.fromGrade} → G{m.toGrade}</strong>
                    <p className="muted">{formatDate(m.date)}</p>
                  </li>
                ))}
              </ul>
            ) : (
              <EmptyState title="No promotions recorded yet" message="Official career milestones will appear here." />
            )}
          </section>
        </div>
      </div>
    </>
  );
}

export default function MyDevelopment() {
  return (
    <EmployeePage title="My Development" load={api.myDevelopment}>
      {(data) => <Development data={data} />}
    </EmployeePage>
  );
}
