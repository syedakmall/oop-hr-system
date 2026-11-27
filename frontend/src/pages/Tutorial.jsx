import { Link } from 'react-router-dom';
import './Tutorial.css';

const STEPS = [
  {
    title: 'Dashboard',
    points: [
      'Quick overview of your staff',
      'See who is eligible for promotion',
      'Click a name to open it',
    ],
  },
  {
    title: 'Employees',
    points: [
      'Search and filter staff',
      <>Press <strong>Add employee</strong> to add someone</>,
      'Click a name to edit or deactivate',
    ],
  },
  {
    title: 'Reviews',
    points: [
      'Pick an employee and a quarter',
      'Rate each area from 1 to 5',
    ],
  },
  {
    title: 'Leave',
    points: [
      'Log annual, medical or emergency leave',
      'Balance is checked for you',
    ],
  },
  {
    title: 'Promotion Centre',
    points: [
      'Pick an employee to see if they pass the rules',
      'If they pass, set the new salary and promote',
    ],
  },
  {
    title: 'AI features',
    points: [
      <>In <strong>Promotion Centre</strong>, press <strong>Generate AI report</strong> for one person</>,
      <>Or open <strong>Compare candidates</strong> and press <strong>Compare with AI</strong></>,
      'The AI never sees names. It suggests, you decide',
    ],
  },
];


export default function Tutorial() {
  return (
    <div className="tutorial">
      <header className="tut-top">
        <Link to="/login" className="tut-wordmark">OOP HR</Link>
        <Link to="/login" className="btn btn--sm">Sign in</Link>
      </header>

      <main className="tut-body">
        <h1>How to use OOP HR</h1>
        <p className="tut-lead">
          Sign in with the demo account <span className="mono">admin</span> / <span className="mono">admin123</span> to follow along.
        </p>

        <ol className="tut-steps">
          {STEPS.map(({ title, points }, i) => (
            <li key={title}>
              <span className="tut-num" aria-hidden="true">{i + 1}</span>
              <div>
                <h2>{title}</h2>
                <ul className="tut-points">
                  {points.map((p, j) => <li key={j}>{p}</li>)}
                </ul>
              </div>
            </li>
          ))}
        </ol>

        <div className="tut-cta">
          <Link to="/login" className="btn btn--primary">Sign in to get started</Link>
        </div>
      </main>
    </div>
  );
}
