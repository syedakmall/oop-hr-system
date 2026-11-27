import { useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { CalendarDays, ChartLine, ClipboardCheck, LayoutDashboard, LogOut, Menu, TrendingUp, Users, X } from 'lucide-react';
import './Layout.css';

const NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/employees', label: 'Employees', icon: Users },
  { to: '/reviews', label: 'Reviews', icon: ClipboardCheck },
  { to: '/leave', label: 'Leave', icon: CalendarDays },
  { to: '/promotions', label: 'Promotion Centre', icon: TrendingUp },
  { to: '/progress', label: 'Progress', icon: ChartLine },
];

/** Left sidebar + page area. Every logged-in page is rendered inside <Outlet />. */
export default function Layout() {
  const navigate = useNavigate();
  const location = useLocation();
  const username = sessionStorage.getItem('hr_user') || 'admin';
  const [menuFor, setMenuFor] = useState(null); // the path the phone menu was opened on
  const menuOpen = menuFor === location.pathname; // navigating closes it

  function logout() {
    sessionStorage.removeItem('hr_logged_in');
    sessionStorage.removeItem('hr_user');
    navigate('/login', { replace: true });
  }

  return (
    <div className="shell">
      <aside className={`sidebar ${menuOpen ? 'is-open' : ''}`}>
        <div className="sidebar-top">
          <NavLink to="/" className="wordmark" aria-label="OOP HR, dashboard">OOP HR</NavLink>
          <button type="button" className="icon-btn menu-btn" aria-expanded={menuOpen} aria-controls="main-nav"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            onClick={() => setMenuFor(menuOpen ? null : location.pathname)}>
            {menuOpen ? <X size={20} aria-hidden="true" /> : <Menu size={20} aria-hidden="true" />}
          </button>
        </div>

        <nav className="nav" id="main-nav" aria-label="Main">
          {NAV.map(({ to, label, icon: Icon, end }) => (
            <NavLink key={to} to={to} end={end} className="nav-link">
              <Icon size={18} aria-hidden="true" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-foot">
          <div>
            <div className="user-name">{username}</div>
            <div className="user-role">HR Manager</div>
          </div>
          <button type="button" className="btn btn--quiet btn--sm" onClick={logout}>
            <LogOut size={16} aria-hidden="true" /> Log out
          </button>
        </div>
      </aside>

      <main className="main" id="content">
        <Outlet />
      </main>
    </div>
  );
}
