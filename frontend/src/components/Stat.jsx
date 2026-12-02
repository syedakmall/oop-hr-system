// One figure in a stat row: label, figure and a small note
export default function Stat({ label, sub, figure, unit, note }) {
  return (
    <div className="stat">
      <div className="stat-label">{label}</div>
      {sub && <div className="stat-sub">{sub}</div>}
      <div className="stat-figure">{figure}{unit && <small>{unit}</small>}</div>
      {note && <div className="stat-note">{note}</div>}
    </div>
  );
}
