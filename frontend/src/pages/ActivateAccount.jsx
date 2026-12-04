import { useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { api } from '../api';
import PasswordField from '../components/PasswordField';
import Mark from '../components/Mark';
import './Login.css';

// Two steps: check ID, email and code, then choose a password
export default function ActivateAccount({ onActivated }) {
  const navigate = useNavigate();
  const [proof, setProof] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const formRef = useRef(null);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    const form = event.currentTarget;
    const fields = Object.fromEntries(new FormData(form));
    setError('');
    setBusy(true);
    try {
      if (proof) {
        await api.completeActivation({ ...proof, ...fields });
        if (formRef.current !== form) return; // the user went back while saving
        form.reset();
        setProof(null);
        onActivated();
        navigate('/login', { replace: true });
      } else {
        await api.verifyActivation(fields);
        if (formRef.current === form) setProof(fields);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  let buttonText = proof ? 'Activate account' : 'Verify details';
  if (busy) buttonText = 'Please wait...';

  return (
    <main className="login">
      <div className="login-logo"><Mark /> OOP HR</div>
      <section className="login-card" aria-labelledby="activate-heading">
        <h1 id="activate-heading">{proof ? 'Create your password' : 'Activate your account'}</h1>
        <p className="muted">
          {proof
            ? "Choose the password you'll use to sign in to your employee portal."
            : 'Ask HR for your private activation code. Use the email address on your employee record.'}
        </p>
        <form key={proof ? 'password' : 'verify'} ref={formRef} onSubmit={submit} noValidate className="login-form">
          <fieldset disabled={busy} className="account-fields">
            {proof ? (
              <>
                <PasswordField name="newPassword" label="New password" />
                <PasswordField name="confirmation" label="Confirm new password" />
              </>
            ) : (
              <>
                <label className="field">Employee ID<input className="input" name="employeeId" autoComplete="username" autoFocus /></label>
                <label className="field">Registered email<input className="input" name="email" type="email" autoComplete="email" /></label>
                <label className="field">Activation code<input className="input mono" name="code" autoComplete="off" spellCheck={false} /></label>
              </>
            )}
            {error && <p role="alert" className="note note--quiet">{error}</p>}
            <button className="btn btn--primary" type="submit">{buttonText}</button>
          </fieldset>
          {proof && (
            <button type="button" className="btn btn--quiet login-back" disabled={busy}
              onClick={() => { setProof(null); setError(''); }}>
              <ArrowLeft size={16} aria-hidden="true" /> Back to activation details
            </button>
          )}
        </form>
        <div className="login-links"><Link to="/login">Back to sign in</Link></div>
      </section>
      <p className="login-foot">FOP project · Universiti Malaya</p>
    </main>
  );
}
