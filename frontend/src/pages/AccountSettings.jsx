import { useState } from 'react';
import { Loader2 } from 'lucide-react';
import { api } from '../api';
import { ErrorState, Loading, useApi } from '../components/ui';

// Change your own password. Java then ends every session.
export default function AccountSettings({ onChanged, hr = false, username }) {
  // HR has no employee record, so only employees load their overview
  const { data: overview, error: loadError, reload } = useApi(() => (hr ? Promise.resolve(null) : api.myOverview()), [hr]);
  const me = hr
    ? { name: username.charAt(0).toUpperCase() + username.slice(1), employeeId: username, role: 'HR Manager' }
    : overview && { ...overview, role: 'Employee' };
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    const form = event.currentTarget;
    const fields = Object.fromEntries(new FormData(form));
    if (fields.newPassword !== fields.confirmation) {
      setError('The two new passwords do not match.');
      return;
    }
    setError('');
    setBusy(true);
    try {
      await (hr ? api.changeAdminPassword(fields) : api.changePassword(fields));
      form.reset();
      onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (loadError) return <div className="page"><ErrorState error={loadError} onRetry={reload} /></div>;
  if (!me) return <div className="page"><Loading rows={4} label="Loading your account" /></div>;

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>My account</h1>
          <p>Your sign-in details and password.</p>
        </div>
      </header>

      <div className="cols cols--side">
        <section aria-labelledby="who-h">
          <div className="section-head"><h2 id="who-h">Signed in as</h2></div>
          <dl className="record">
            <div><dt>Name</dt><dd>{me.name}</dd></div>
            <div><dt>Username</dt><dd><span className="mono">{me.employeeId}</span></dd></div>
            <div><dt>Role</dt><dd>{me.role}</dd></div>
            {me.email && <div><dt>Email</dt><dd>{me.email}</dd></div>}
          </dl>
        </section>

        <form className="panel" onSubmit={submit} noValidate aria-labelledby="pw-h">
          <div className="panel-head"><h2 id="pw-h">Change password</h2></div>
          <fieldset className="panel-body stack" style={{ gap: 'var(--space-md)', border: 0, margin: 0, minWidth: 0 }} disabled={busy}>
            <div className="field">
              <label htmlFor="pw-current">Current password</label>
              <input id="pw-current" name="currentPassword" type="password" className="input" autoComplete="current-password" />
            </div>
            <div className="field">
              <label htmlFor="pw-next">New password</label>
              <input id="pw-next" name="newPassword" type="password" className="input" autoComplete="new-password" aria-describedby="pw-hint" />
              <span id="pw-hint" className="small muted">Must be different from your current password. You will sign in again after saving.</span>
            </div>
            <div className="field">
              <label htmlFor="pw-confirm">Repeat new password</label>
              <input id="pw-confirm" name="confirmation" type="password" className="input" autoComplete="new-password" />
            </div>
            {error && <div className="note note--quiet" role="alert">{error}</div>}
            <button type="submit" className="btn btn--primary btn--block">
              {busy && <Loader2 size={16} className="spin" aria-hidden="true" />} Change password
            </button>
          </fieldset>
        </form>
      </div>
    </div>
  );
}
