// Salary box with -50 / +50 buttons
export default function SalaryInput({ value, onChange, disabled, ...input }) {
  return (
    <div className="row">
      <input {...input} type="number" inputMode="decimal" step="any" className="input" value={value}
        disabled={disabled} onChange={(event) => onChange(event.target.value)} />
      {[-50, 50].map((amount) => (
        <button key={amount} type="button" className="btn btn--sm" disabled={disabled}
          aria-label={amount < 0 ? 'Decrease by RM50' : 'Increase by RM50'}
          onClick={() => onChange(String(Number(value) + amount))}>{amount < 0 ? '-50' : '+50'}</button>
      ))}
    </div>
  );
}
