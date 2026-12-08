import { Suspense, useRef, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { CalendarDays, ChartLine, Info, LayoutDashboard, LogOut, Menu, Settings, TrendingUp, Users, X } from 'lucide-react';
import DisplayControls from './DisplayControls';
import Mark from './Mark';
import { Loading } from './ui';
import './Layout.css';

// HR managers see the whole company.
const HR_NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/employees', label: 'Employees', icon: Users },
  { to: '/leave', label: 'Leave', icon: CalendarDays },
  { to: '/promotions', label: 'Promotion Centre', icon: TrendingUp },
  { to: '/settings', label: 'Account Settings', icon: Settings },
];

// Employees only see their own record, in the employee portal.
const EMPLOYEE_NAV = [
  { to: '/employee', label: 'Overview', icon: LayoutDashboard, end: true },
  { to: '/employee/performance', label: 'My Performance', icon: ChartLine },
  { to: '/employee/development', label: 'My Development', icon: TrendingUp },
  { to: '/employee/settings', label: 'Account Settings', icon: Settings },
];

// Sidebar plus the current page (<Outlet />)
export default function Layout({ username, onLogout, employee = false }) {
  const location = useLocation();
  const toggle = useRef(null);
  const nav = employee ? EMPLOYEE_NAV : HR_NAV;
  const [menuFor, setMenuFor] = useState(null); // the path the phone menu was opened on
  const menuOpen = menuFor === location.pathname; // navigating closes it

  return (
    <div className="shell">
      <aside className={`sidebar ${menuOpen ? 'is-open' : ''}`}
        onKeyDown={(e) => { if (e.key === 'Escape' && menuOpen) { setMenuFor(null); toggle.current?.focus(); } }}>
        <div className="sidebar-top">
          <NavLink to={nav[0].to} className="wordmark" aria-label={employee ? 'OOP HR, employee overview' : 'OOP HR, dashboard'}>
            <Mark /> OOP HR
          </NavLink>
          <button ref={toggle} type="button" className="icon-btn menu-btn" aria-expanded={menuOpen} aria-controls="main-nav"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            onClick={() => setMenuFor(menuOpen ? null : location.pathname)}>
            {menuOpen ? <X size={20} aria-hidden="true" /> : <Menu size={20} aria-hidden="true" />}
          </button>
        </div>

        <nav className="nav" id="main-nav" aria-label="Main">
          {nav.map(({ to, label, icon: Icon, end }) => (
            <NavLink key={to} to={to} end={end} className="nav-link">
              <Icon size={18} aria-hidden="true" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-foot">
          <DisplayControls />
          <p className="signed-in" title={username}>
            {username} <span>· {employee ? 'Employee' : 'HR Manager'}</span>
          </p>
          <NavLink to="/tutorial" className="nav-link">
            <Info size={18} aria-hidden="true" /> <span>Help & information</span>
          </NavLink>
          <button type="button" className="nav-link" onClick={onLogout}>
            <LogOut size={18} aria-hidden="true" /> <span>Log out</span>
          </button>
        </div>
      </aside>

      <main className="main" id="content">
        {/* the sidebar stays put while the next page downloads */}
        <Suspense fallback={<div className="page"><Loading label="Loading page" /></div>}>
          <Outlet />
        </Suspense>
      </main>
    </div>
  );
}
