import { useState } from 'react';
import { KeyRound } from 'lucide-react';
import { api } from '../api';
import { Modal, useApi } from './ui';
import '../styles/account-forms.css';

const LABELS = {
  NOT_ACTIVATED: 'Not activated',
  ISSUED: 'Code issued',
  ACTIVE: 'Active',
  EXPIRED: 'Code expired',
  LOCKED: 'Code locked',
  INACTIVE: 'Access unavailable while employment is inactive',
};

// HR card: account status and a button to issue an activation code
export default function AccountAccess({ employeeId }) {
  const { data, loading, error, reload } = useApi(() => api.accountStatus(employeeId), [employeeId]);
  const [confirming, setConfirming] = useState(false);
  const [issued, setIssued] = useState(null);
  const [busy, setBusy] = useState(false);
  const [issueError, setIssueError] = useState('');
  const [copyNotice, setCopyNotice] = useState('');

  const status = data?.status;
  let action = null;
  if (status === 'NOT_ACTIVATED') action = 'Generate activation code';
  else if (['ISSUED', 'LOCKED', 'EXPIRED'].includes(status)) action = 'Reissue activation code';
  else if (status === 'ACTIVE') action = 'Reset password with new code';

  async function issue() {
    if (busy) return;
    setBusy(true);
    setConfirming(false);
    setIssued(null);
    setIssueError('');
    setCopyNotice('');
    try {
      setIssued(await api.issueAccountCode(employeeId));
    } catch (err) {
      setIssueError(err.message);
    } finally {
      reload();
      setBusy(false);
    }
  }

  async function copy() {
    try {
      await navigator.clipboard.writeText(issued.code);
      setCopyNotice('Code copied.');
    } catch {
      setCopyNotice('Select the code and copy it manually.');
    }
  }

  let statusText = LABELS[status] || 'Unavailable';
  if (busy) statusText = 'Issuing code...';
  else if (loading) statusText = 'Checking...';

  return (
    <section aria-labelledby="account-access-heading" className="card account-access">
      <div className="card-head">
        <h2 id="account-access-heading"><KeyRound size={18} aria-hidden="true" /> Account access</h2>
      </div>
      <div className="card-body">
        <dl className="record record--compact">
          <div>
            <dt>Portal account status</dt>
            <dd aria-live="polite">{statusText}</dd>
          </div>
        </dl>

        {issueError && <p className="note note--quiet" role="alert">{issueError}</p>}
        {error && (
          <p role="alert">{error.message} <button className="btn btn--sm" onClick={reload}>Retry status</button></p>
        )}
        {!busy && !loading && !error && action && (
          <button className="btn btn--sm" onClick={() => setConfirming(true)}>{action}</button>
        )}

        {confirming && (
          <Modal narrow title={action} onClose={() => setConfirming(false)}
            footer={
              <>
                <button autoFocus className="btn" onClick={() => setConfirming(false)}>Cancel</button>
                <button className="btn btn--primary" onClick={issue}>Confirm issuance</button>
              </>
            }>
            <p>
              {status === 'ACTIVE'
                ? "The employee's current password stops working now. They use the new code to choose a new one."
                : 'Any earlier code for this employee will immediately stop working.'}
            </p>
          </Modal>
        )}

        {issued && (
          <Modal narrow title="Activation code" onClose={() => setIssued(null)}
            footer={
              <>
                {navigator.clipboard?.writeText && <button className="btn" onClick={copy}>Copy code</button>}
                <button autoFocus className="btn btn--primary" onClick={() => setIssued(null)}>Done</button>
              </>
            }>
            <p>Share this code privately with the employee. It is shown only here.</p>
            <p className="issued-code"><code>{issued.code}</code></p>
            <p>
              Expires{' '}
              <time dateTime={issued.expiresAt}>
                {new Date(issued.expiresAt).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'long' })}
              </time>
            </p>
            {copyNotice && <p role="status">{copyNotice}</p>}
          </Modal>
        )}
      </div>
    </section>
  );
}
