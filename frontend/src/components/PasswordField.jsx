import { useId } from 'react';
import '../styles/account-forms.css';

export default function PasswordField({ name, label, autoComplete = 'new-password' }) {
  const id = useId();
  return <div className="field">
    <label htmlFor={id}>{label}</label>
    <input className="input" id={id} name={name} type="password" autoComplete={autoComplete} />
  </div>;
}
