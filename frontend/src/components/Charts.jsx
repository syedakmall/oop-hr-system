import { useEffect, useId, useRef, useState } from 'react';
import './Charts.css';

// Two hand-drawn SVG charts: LineChart and ColumnChart
// eslint-disable-next-line react-refresh/only-export-components
export const SERIES = ['#3282B8', '#C8702A'];

const PAD = { top: 16, right: 16, bottom: 28, left: 36 };
const HEIGHT = 240;

// Width of the chart's box, kept up to date as the window resizes.
function useWidth() {
  const ref = useRef(null);
  const [width, setWidth] = useState(0);
  useEffect(() => {
    const el = ref.current;
    if (!el) return undefined;
    const ro = new ResizeObserver(([entry]) => setWidth(Math.floor(entry.contentRect.width)));
    ro.observe(el);
    return () => ro.disconnect();
  }, []);
  return [ref, width];
}

function Legend({ series, kind }) {
  if (series.length < 2) return null;
  return (
    <ul className="chart-legend">
      {series.map((s) => (
        <li key={s.name}>
          <span className={`key key--${kind}`} style={{ background: s.color }} aria-hidden="true" />
          {s.name}
        </li>
      ))}
    </ul>
  );
}

function Tooltip({ x, width, title, rows }) {
  const left = Math.min(Math.max(x, 70), Math.max(70, width - 70));
  return (
    <div className="chart-tip" style={{ left }} role="status">
      <div className="chart-tip-title">{title}</div>
      {rows.map((r) => (
        <div className="chart-tip-row" key={r.name}>
          <span className="tip-key" style={{ background: r.color }} aria-hidden="true" />
          <strong>{r.value}</strong>
          <span>{r.name}</span>
        </div>
      ))}
    </div>
  );
}

// Table view of the same numbers
function DataTable({ labels, series, format }) {
  return (
    <details className="chart-table">
      <summary>Show as table</summary>
      <div className="table-wrap">
        <table className="table">
          <thead>
            <tr><th>Period</th>{series.map((s) => <th key={s.name} className="num">{s.name}</th>)}</tr>
          </thead>
          <tbody>
            {labels.map((l, i) => (
              <tr key={l}>
                <td><span className="mono">{l}</span></td>
                {series.map((s) => <td key={s.name} className="num">{s.values[i] == null ? 'None' : format(s.values[i])}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  );
}

// Line chart. series: [{ name, color, values }]; null leaves a gap
export function LineChart({ labels, series, min, max, ticks, format = (v) => v, label, detailLabels, describedBy }) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState(null);
  const gradientId = `fill-${useId().replace(/:/g, '')}`;
  const plotW = Math.max(0, width - PAD.left - PAD.right - 44); // 44px room for end labels
  const plotH = HEIGHT - PAD.top - PAD.bottom;
  const x = (i) => PAD.left + (labels.length <= 1 ? plotW / 2 : (i * plotW) / (labels.length - 1));
  const y = (v) => PAD.top + plotH - ((v - min) / (max - min)) * plotH;

  // Split a series at null values
  function runsOf(values) {
    const runs = [];
    let run = [];
    values.forEach((v, i) => {
      if (v == null) { if (run.length) runs.push(run); run = []; return; }
      run.push({ i, x: x(i), y: y(v) });
    });
    if (run.length) runs.push(run);
    return runs;
  }

  // Smooth curve through the points
  function smooth(points) {
    const clamp = (v) => Math.min(PAD.top + plotH, Math.max(PAD.top, v));
    let d = `M${points[0].x.toFixed(1)},${points[0].y.toFixed(1)}`;
    for (let k = 0; k < points.length - 1; k++) {
      const p0 = points[k - 1] || points[k];
      const p1 = points[k];
      const p2 = points[k + 1];
      const p3 = points[k + 2] || p2;
      const c1x = p1.x + (p2.x - p0.x) / 6;
      const c1y = clamp(p1.y + (p2.y - p0.y) / 6);
      const c2x = p2.x - (p3.x - p1.x) / 6;
      const c2y = clamp(p2.y - (p3.y - p1.y) / 6);
      d += `C${c1x.toFixed(1)},${c1y.toFixed(1)} ${c2x.toFixed(1)},${c2y.toFixed(1)} ${p2.x.toFixed(1)},${p2.y.toFixed(1)}`;
    }
    return d;
  }

  function pathFor(values) {
    return runsOf(values).map(smooth).join('');
  }

  // The soft fill under the main line, down to the bottom of the plot.
  function areaFor(values) {
    const bottom = (PAD.top + plotH).toFixed(1);
    return runsOf(values).filter((r) => r.length > 1)
      .map((r) => `${smooth(r)}L${r[r.length - 1].x.toFixed(1)},${bottom}L${r[0].x.toFixed(1)},${bottom}Z`).join('');
  }

  // Dots only where you hover, or for a value that stands alone.
  function showDot(values, i) {
    return hover === i || (values[i - 1] == null && values[i + 1] == null);
  }

  function nearest(clientX) {
    const box = ref.current.getBoundingClientRect();
    const px = clientX - box.left;
    let best = 0;
    for (let i = 1; i < labels.length; i++) {
      if (Math.abs(x(i) - px) < Math.abs(x(best) - px)) best = i;
    }
    return best;
  }

  function onKey(e) {
    if (e.key === 'ArrowRight') setHover((h) => Math.min(labels.length - 1, (h ?? -1) + 1));
    else if (e.key === 'ArrowLeft') setHover((h) => Math.max(0, (h ?? labels.length) - 1));
    else if (detailLabels && e.key === 'Home') setHover(0);
    else if (detailLabels && e.key === 'End') setHover(labels.length - 1);
    else if (e.key === 'Escape') setHover(null);
    else return;
    e.preventDefault();
  }

  // end labels, nudged apart if they overlap
  const ends = series.map((s) => {
    let i = s.values.length - 1;
    while (i >= 0 && s.values[i] == null) i--;
    return i < 0 ? null : { i, v: s.values[i], color: s.color, name: s.name };
  });

  return (
    <div className="chart">
      <Legend series={series} kind="line" />
      <div className="chart-box" ref={ref}
        onPointerDown={detailLabels ? (e) => setHover(nearest(e.clientX)) : undefined}
        onPointerLeave={(e) => { if (!detailLabels || (e.pointerType !== 'touch' && !e.currentTarget.contains(document.activeElement))) setHover(null); }}
        onPointerMove={(e) => width && setHover(nearest(e.clientX))}>
        {width > 0 && (
          <svg width={width} height={HEIGHT} role={detailLabels ? 'slider' : 'img'} aria-label={label} aria-describedby={describedBy}
            aria-valuemin={detailLabels ? 1 : undefined} aria-valuemax={detailLabels ? labels.length : undefined}
            aria-valuenow={detailLabels ? (hover ?? 0) + 1 : undefined}
            aria-valuetext={detailLabels ? `${detailLabels[hover ?? 0]}, ${series[0].values[hover ?? 0] ?? 'No recorded score'}` : undefined}
            onFocus={detailLabels ? () => setHover((h) => h ?? 0) : undefined} tabIndex={0} onKeyDown={onKey}
            onBlur={() => setHover(null)}>
            <defs>
              <linearGradient id={gradientId} x1="0" x2="0" y1="0" y2="1">
                <stop offset="0%" stopColor={series[0]?.color} stopOpacity="0.18" />
                <stop offset="100%" stopColor={series[0]?.color} stopOpacity="0" />
              </linearGradient>
            </defs>
            {series[0] && <path className="area" d={areaFor(series[0].values)} fill={`url(#${gradientId})`} />}
            {ticks.map((t) => (
              <g key={t}>
                <line className="grid" x1={PAD.left} x2={PAD.left + plotW} y1={y(t)} y2={y(t)} />
                <text className="tick" x={PAD.left - 8} y={y(t)} dy="0.32em" textAnchor="end">{format(t)}</text>
              </g>
            ))}
            {labels.map((l, i) => (
              (labels.length <= 8 || i % 2 === (labels.length - 1) % 2) && (
                <text key={l} className="tick" x={x(i)} y={HEIGHT - 8} textAnchor="middle">{l}</text>
              )
            ))}
            {hover != null && <line className="crosshair" x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={PAD.top + plotH} />}
            {series.map((s) => <path key={s.name} className="line" d={pathFor(s.values)} stroke={s.color} />)}
            {series.map((s) => s.values.map((v, i) => (v == null || !showDot(s.values, i) ? null : (
              <circle key={`${s.name}${i}`} className={hover === i ? 'dot dot--on' : 'dot'} cx={x(i)} cy={y(v)} r={4} fill={s.color} />
            ))))}
            {ends.map((e, k) => e && (
              <text key={e.name} className="end-label" x={x(e.i) + 10}
                y={y(e.v) + (ends.length > 1 && ends[1 - k] && Math.abs(y(e.v) - y(ends[1 - k].v)) < 14 ? (k === 0 ? -7 : 7) : 0)}
                dy="0.32em">{format(e.v)}</text>
            ))}
          </svg>
        )}
        {hover != null && width > 0 && (
          <Tooltip x={x(hover)} width={width} title={detailLabels?.[hover] ?? labels[hover]}
            rows={series.map((s) => ({ name: s.name, color: s.color, value: s.values[hover] == null ? (detailLabels ? 'No score' : 'None') : format(s.values[hover]) }))} />
        )}
      </div>
      <DataTable labels={labels} series={series} format={format} />
    </div>
  );
}

// Rectangle with rounded top corners only (square at the baseline).
function topRounded(x, y, w, h, r) {
  const rr = Math.min(r, h, w / 2);
  return `M${x},${y + h}V${y + rr}Q${x},${y} ${x + rr},${y}H${x + w - rr}Q${x + w},${y} ${x + w},${y + rr}V${y + h}Z`;
}

// Stacked column chart. Java sends the totals.
export function ColumnChart({ labels, series, totals, format = (v) => v, label, unit = '' }) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState(null);
  const plotW = Math.max(0, width - PAD.left - PAD.right);
  const plotH = HEIGHT - PAD.top - PAD.bottom;
  const top = niceMax(Math.max(1, ...totals));
  const ticks = [0, top / 2, top];
  const band = labels.length ? plotW / labels.length : 0;
  const barW = Math.min(24, band * 0.6);
  const y = (v) => PAD.top + plotH - (v / top) * plotH;

  function onKey(e) {
    if (e.key === 'ArrowRight') setHover((h) => Math.min(labels.length - 1, (h ?? -1) + 1));
    else if (e.key === 'ArrowLeft') setHover((h) => Math.max(0, (h ?? labels.length) - 1));
    else if (e.key === 'Escape') setHover(null);
    else return;
    e.preventDefault();
  }

  return (
    <div className="chart">
      <Legend series={series} kind="bar" />
      <div className="chart-box" ref={ref} onPointerLeave={() => setHover(null)}>
        {width > 0 && (
          <svg width={width} height={HEIGHT} role="img" aria-label={label} tabIndex={0} onKeyDown={onKey}
            onBlur={() => setHover(null)}>
            {ticks.map((t) => (
              <g key={t}>
                <line className="grid" x1={PAD.left} x2={PAD.left + plotW} y1={y(t)} y2={y(t)} />
                <text className="tick" x={PAD.left - 8} y={y(t)} dy="0.32em" textAnchor="end">{format(t)}</text>
              </g>
            ))}
            {labels.map((l, i) => {
              const cx = PAD.left + band * i + band / 2;
              let base = 0;
              const visible = series.filter((s) => s.values[i] > 0);
              return (
                <g key={l} className={hover === i ? 'col col--on' : 'col'}>
                  {series.map((s) => {
                    const v = s.values[i] || 0;
                    if (v <= 0) return null;
                    const y0 = y(base);
                    base += v;
                    const isTop = s === visible[visible.length - 1];
                    const gap = isTop ? 0 : 2; // 2px gap between stacked segments
                    const h = Math.max(0, y0 - y(base) - gap);
                    return isTop
                      ? <path key={s.name} d={topRounded(cx - barW / 2, y(base), barW, h, 6)} fill={s.color} />
                      : <rect key={s.name} x={cx - barW / 2} y={y(base) + gap} width={barW} height={h} fill={s.color} />;
                  })}
                  {(labels.length <= 8 || i % 2 === (labels.length - 1) % 2) && (
                    <text className="tick" x={cx} y={HEIGHT - 8} textAnchor="middle">{l}</text>
                  )}
                  <rect className="hit" x={PAD.left + band * i} y={PAD.top} width={band} height={plotH}
                    onPointerEnter={() => setHover(i)} />
                </g>
              );
            })}
          </svg>
        )}
        {hover != null && width > 0 && (
          <Tooltip x={PAD.left + band * hover + band / 2} width={width}
            title={`${labels[hover]}: ${format(totals[hover])}${unit}`}
            rows={series.map((s) => ({ name: s.name, color: s.color, value: format(s.values[hover] || 0) + unit }))} />
        )}
      </div>
      <DataTable labels={labels} series={series} format={format} />
    </div>
  );
}

function niceMax(v) {
  const steps = [2, 4, 6, 10, 20, 40, 60, 100, 200, 400, 600, 1000];
  return steps.find((s) => s >= v) || Math.ceil(v / 1000) * 1000;
}
