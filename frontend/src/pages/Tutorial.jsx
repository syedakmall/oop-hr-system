import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { api } from '../api';
import Mark from '../components/Mark';
import './Tutorial.css';

// One short step per page, each point one line long.
const HR_STEPS = [
  { title: 'Dashboard', points: [
    'See headcount, who is on leave and who is ready for promotion.',
    <>Use <strong>Ask about your people</strong> on the right, e.g. "Which interns have the best scores?"</>,
  ] },
  { title: 'Employees', points: [
    <>Search staff, or press <strong>Add employee</strong>.</>,
    'Open a name to edit, deactivate or see their history.',
  ] },
  { title: 'Account Access', points: [
    <>On an employee's page, press <strong>Generate activation code</strong> and share it privately.</>,
    'Codes work once and expire after 24 hours. Reissue one if it is lost.',
  ] },
  { title: 'Reviews and Leave', points: [
    'Open an employee and press Add review to rate a quarter from 1 to 5.',
    'Log annual, medical or emergency leave. The balance is checked for you.',
  ] },
  { title: 'Promotion Centre', points: [
    'Pick someone to see if they pass the rules, then set the new salary.',
    'The AI report and comparison never see names. It suggests, you decide.',
  ] },
  { title: 'Account Settings', points: [
    'Change your HR password. You sign in again afterwards.',
  ] },
];

const EMPLOYEE_STEPS = [
  { title: 'Activate your account', points: [
    'Ask HR for your activation code.',
    <>Open <Link to="/activate">Activate your account</Link>, enter your ID, email and code, then choose a password.</>,
  ] },
  { title: 'Sign in', points: [
    'Your username is your employee ID, for example E002.',
  ] },
  { title: 'Overview', points: [
    'Your details, latest review and leave balance.',
    <>Use <strong>Ask about my record</strong> on the right, e.g. "How many leave days do I have?"</>,
  ] },
  { title: 'My Performance', points: [
    'Your review scores over time, and each review in full.',
  ] },
  { title: 'My Development', points: [
    'Which promotion rules you already meet.',
    <>Press <strong>Show my plan</strong> for the steps to your next grade. HR makes the final decision.</>,
  ] },
  { title: 'Account Settings', points: [
    'Change your password. Forgot it? Ask HR to reset it.',
  ] },
];

export default function Tutorial() {
  const [params, setParams] = useSearchParams();
  const [me, setMe] = useState(null); // who is signed in, if anyone

  useEffect(() => {
    api.session().then(setMe).catch(() => setMe(null));
  }, []);

  // signed-in employees see their guide first; the switch still works
  const choice = params.get('guide');
  const employee = choice ? choice === 'employee' : me?.role === 'EMPLOYEE';
  const steps = employee ? EMPLOYEE_STEPS : HR_STEPS;
  const home = me?.role === 'EMPLOYEE' ? '/employee' : '/';

  return (
    <div className="tutorial">
      <header className="tut-top">
        <Link to={me ? home : '/login'} className="tut-wordmark"><Mark /> OOP HR</Link>
        {me ? (
          <Link to={home} className="btn btn--sm"><ArrowLeft size={15} aria-hidden="true" /> Back</Link>
        ) : (
          <Link to="/login" className="btn btn--sm">Sign in</Link>
        )}
      </header>

      <main className="tut-body">
        <h1>How to use OOP HR</h1>
        <p className="tut-lead">A quick guide to each page. Pick yours below.</p>

        {/* HR / Employee switch, kept in the URL (?guide=employee) */}
        <div className="keys tut-switch" role="group" aria-label="Show the guide for">
          <button type="button" aria-pressed={!employee} onClick={() => setParams({ guide: 'hr' }, { replace: true })}>For HR</button>
          <button type="button" aria-pressed={employee} onClick={() => setParams({ guide: 'employee' }, { replace: true })}>For employees</button>
        </div>

        <ol className="tut-steps" aria-label={employee ? 'Guide for employees' : 'Guide for HR'}>
          {steps.map(({ title, points }, i) => (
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

        {!me && (
          <div className="tut-cta">
            <Link to="/login" className="btn btn--primary">Sign in to get started</Link>
          </div>
        )}
      </main>
    </div>
  );
}
