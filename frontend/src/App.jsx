import { Navigate, Route, Routes } from 'react-router-dom';
import Layout from './components/Layout.jsx';
import Login from './pages/Login.jsx';
import Tutorial from './pages/Tutorial.jsx';
import Dashboard from './pages/Dashboard.jsx';
import Employees from './pages/Employees.jsx';
import EmployeeDetail from './pages/EmployeeDetail.jsx';
import Reviews from './pages/Reviews.jsx';
import Leave from './pages/Leave.jsx';
import Promotions from './pages/Promotions.jsx';
import Progress from './pages/Progress.jsx';

/** Only lets logged-in users through; everyone else is sent to /login. */
function RequireAuth({ children }) {
  const loggedIn = sessionStorage.getItem('hr_logged_in') === 'true';
  return loggedIn ? children : <Navigate to="/login" replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/tutorial" element={<Tutorial />} />
      <Route
        element={
          <RequireAuth>
            <Layout />
          </RequireAuth>
        }
      >
        <Route path="/" element={<Dashboard />} />
        <Route path="/employees" element={<Employees />} />
        <Route path="/employees/:id" element={<EmployeeDetail />} />
        <Route path="/reviews" element={<Reviews />} />
        <Route path="/leave" element={<Leave />} />
        <Route path="/promotions" element={<Promotions />} />
        <Route path="/progress" element={<Progress />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
