import { Navigate, Route, Routes } from 'react-router-dom';
import { lazy, Suspense, useEffect, useState } from 'react';
import { api } from './api.js';
import { Loading, ErrorState } from './components/ui.jsx';
import { useToast } from './components/Toast.jsx';
import Layout from './components/Layout.jsx';
import Login from './pages/Login.jsx';

// Pages load the first time they are opened
const ActivateAccount = lazy(() => import('./pages/ActivateAccount.jsx'));
const AccountSettings = lazy(() => import('./pages/AccountSettings.jsx'));
const Tutorial = lazy(() => import('./pages/Tutorial.jsx'));
const Dashboard = lazy(() => import('./pages/Dashboard.jsx'));
const Employees = lazy(() => import('./pages/Employees.jsx'));
const EmployeeDetail = lazy(() => import('./pages/EmployeeDetail.jsx'));
const Leave = lazy(() => import('./pages/Leave.jsx'));
const Promotions = lazy(() => import('./pages/Promotions.jsx'));
const EmployeeOverview = lazy(() => import('./pages/EmployeeOverview.jsx'));
const MyPerformance = lazy(() => import('./pages/MyPerformance.jsx'));
const MyDevelopment = lazy(() => import('./pages/MyDevelopment.jsx'));

// Shows sign-in, the employee portal or the HR pages
function SessionRoutes() {
  const [identity, setIdentity] = useState(undefined);
  const [error, setError] = useState(null);
  const [attempt, setAttempt] = useState(0);
  const [expired, setExpired] = useState(false);
  const [loginNotice, setLoginNotice] = useState('');
  const toast = useToast();

  useEffect(() => {
    let active = true;
    const ended = () => { setIdentity(null); setExpired(true); };
    window.addEventListener('hr-session-ended', ended);
    api.session().then((user) => {
      if (active) setIdentity(user);
    }).catch((err) => {
      if (!active) return;
      if (err.status === 401) setIdentity(null);
      else setError(err);
    });
    return () => {
      active = false;
      window.removeEventListener('hr-session-ended', ended);
    };
  }, [attempt]);

  // after a password change, both portals send the user back to sign in
  function passwordChanged() {
    setLoginNotice('Password changed. Sign in again with your new password.');
    setExpired(false);
    setIdentity(null);
  }

  async function logout() {
    try {
      await api.logout();
      setExpired(false);
      setIdentity(null);
    } catch (err) {
      if (err.status !== 401) toast.error(err);
    }
  }

  if (error) return <ErrorState error={error} onRetry={() => { setError(null); setAttempt(attempt + 1); }} />;
  if (identity === undefined) return <Loading label="Checking sign-in" />;
  if (!identity) return (
    <Routes>
      <Route path="/login" element={<Login expired={expired} notice={loginNotice} onLogin={(user) => {
        setExpired(false); setLoginNotice(''); setIdentity(user);
      }} />} />
      <Route path="/activate" element={<ActivateAccount onActivated={() => {
        setExpired(false); setLoginNotice('Account activated. Sign in with your employee ID and new password.');
      }} />} />
      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  );
  if (identity.role === 'EMPLOYEE') return (
    <Routes>
      <Route path="/employee" element={<Layout key={identity.username} employee username={identity.username} onLogout={logout} />}>
        <Route index element={<EmployeeOverview />} />
        <Route path="performance" element={<MyPerformance />} />
        <Route path="development" element={<MyDevelopment />} />
        <Route path="settings" element={<AccountSettings onChanged={passwordChanged} />} />
      </Route>
      <Route path="*" element={<Navigate to="/employee" replace />} />
    </Routes>
  );
  if (identity.role !== 'ADMIN') return <p role="alert">Unrecognised account role.</p>;
  return (
    <Routes>
      <Route element={<Layout username={identity.username} onLogout={logout} />}>
        <Route path="/" element={<Dashboard name={identity.username} />} />
        <Route path="/employees" element={<Employees />} />
        <Route path="/employees/:id" element={<EmployeeDetail />} />
        <Route path="/leave" element={<Leave />} />
        <Route path="/promotions" element={<Promotions />} />
        <Route path="/settings" element={<AccountSettings hr username={identity.username} onChanged={passwordChanged} />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <Suspense fallback={<Loading label="Loading page" />}>
      <Routes>
        <Route path="/tutorial" element={<Tutorial />} />
        <Route path="*" element={<SessionRoutes />} />
      </Routes>
    </Suspense>
  );
}
