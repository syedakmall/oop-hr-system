import { useRef, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { Loader2, Lock, User } from 'lucide-react';
import { api } from '../api';
import './Login.css';

export default function Login() {
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const userRef = useRef(null);

  if (sessionStorage.getItem('hr_logged_in') === 'true') {
    return <Navigate to="/" replace />;
  }

  async function submit(e) {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const result = await api.login(username, password);
      sessionStorage.setItem('hr_logged_in', 'true');
      sessionStorage.setItem('hr_user', result.username);
      navigate('/', { replace: true });
    } catch (err) {
      setError(err.message); // e.g. InvalidLoginException: "Incorrect username or password."
      userRef.current?.focus();
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login">
      <section className="login-card" aria-labelledby="login-h">
        <div className="login-wordmark">OOP HR</div>
        <h1 id="login-h">Sign in</h1>
        <p className="muted">Manage employees, reviews, leave and promotions.</p>

        <form onSubmit={submit} className="login-form" noValidate>
          <div className="field">
            <label htmlFor="username">Username</label>
            <div className="with-icon">
              <User size={16} aria-hidden="true" />
              <input id="username" name="username" ref={userRef} className="input" value={username} autoFocus
                autoComplete="username" aria-invalid={Boolean(error)} aria-describedby={error ? 'login-error' : undefined}
                onChange={(e) => setUsername(e.target.value)} />
            </div>
          </div>
          <div className="field">
            <label htmlFor="password">Password</label>
            <div className="with-icon">
              <Lock size={16} aria-hidden="true" />
              <input id="password" name="password" type="password" className="input" value={password}
                autoComplete="current-password" aria-invalid={Boolean(error)}
                onChange={(e) => setPassword(e.target.value)} />
            </div>
          </div>

          {error && <div className="note note--quiet" id="login-error" role="alert">{error}</div>}

          <button type="submit" className="btn btn--primary btn--block" disabled={loading}>
            {loading && <Loader2 size={16} className="spin" aria-hidden="true" />} Sign in
          </button>
        </form>

        <p className="login-hint">Demo account: <span className="mono">admin</span> / <span className="mono">admin123</span></p>
        <p className="login-hint login-hint--link"><Link to="/tutorial">New here? Read the quick tutorial</Link></p>
      </section>
    </main>
  );
}
