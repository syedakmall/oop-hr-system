import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Loader2, Lock, User } from 'lucide-react';
import { api } from '../api';
import Mark from '../components/Mark';
import './Login.css';

// Sign-in for HR and employees
export default function Login({ onLogin, expired, notice }) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);
  const userRef = useRef(null);

  async function submit(e) {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const result = await api.login(username, password);
      onLogin(result);
    } catch (err) {
      setError(err);
      userRef.current?.focus();
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login">
      <div className="login-logo"><Mark /> OOP HR</div>

      <section className="login-card" aria-labelledby="login-h">
        <h1 id="login-h">Welcome back</h1>
        <p className="muted">Sign in to your employee portal or HR workspace.</p>

        {expired && <p role="status" className="note note--quiet login-note">Your session ended. Sign in again to continue.</p>}
        {notice && <p role="status" className="note note--quiet login-note">{notice}</p>}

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

          {error && (
            <div className="note note--quiet" id="login-error" role="alert">
              <div>
                {error.message}
                {error.errorName === 'InvalidLoginException' && (
                  <p className="muted">Forgot your password? Contact HR to request a reset.</p>
                )}
              </div>
            </div>
          )}

          <button type="submit" className="btn btn--primary btn--block login-submit" disabled={loading}>
            {loading && <Loader2 size={16} className="spin" aria-hidden="true" />} Sign in
          </button>
        </form>

        <div className="login-links">
          <p>First time signing in as an employee? <Link to="/activate">Activate your account</Link></p>
          <Link to="/tutorial" className="login-tutorial">New here? Read the quick tutorial <ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>

      <p className="login-foot">FOP project · Universiti Malaya</p>
    </main>
  );
}
