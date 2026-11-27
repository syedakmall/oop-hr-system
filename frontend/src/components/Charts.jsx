import { useEffect, useRef, useState } from 'react';
import './Charts.css';

/*
 * Two small hand-built SVG charts (no chart library):
 *   <LineChart>      change over time, one or two series, crosshair + tooltip
 *   <ColumnChart>    stacked columns per month, per-column tooltip
 * Series colours were checked with the dataviz palette validator
 * (#3282B8 + #C8702A: lightness, chroma, colour-blind separation and 3:1 contrast all pass).
 */
// eslint-disable-next-line react-refresh/only-export-components
export const SERIES = ['#3282B8', '#C8702A'];

const PAD = { top: 16, right: 16, bottom: 28, left: 36 };
const HEIGHT = 240;

/** Width of the chart's box, kept up to date as the window resizes. */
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

/** Table view of the same numbers, so nothing is only readable by hovering. */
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

/**
 * Line chart. series: [{ name, color, values: [number|null] }], one value per label.
 * Gaps (null) break the line. The last value of each series is labelled at the end.
 */
export function LineChart({ labels, series, min, max, ticks, format = (v) => v, label }) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState(null);
  const plotW = Math.max(0, width - PAD.left - PAD.right - 44); // 44px room for end labels
  const plotH = HEIGHT - PAD.top - PAD.bottom;
  const x = (i) => PAD.left + (labels.length <= 1 ? plotW / 2 : (i * plotW) / (labels.length - 1));
  const y = (v) => PAD.top + plotH - ((v - min) / (max - min)) * plotH;

  function pathFor(values) {
    let d = '';
    let pen = false;
    values.forEach((v, i) => {
      if (v == null) { pen = false; return; }
      d += `${pen ? 'L' : 'M'}${x(i).toFixed(1)},${y(v).toFixed(1)}`;
      pen = true;
    });
    return d;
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
    else if (e.key === 'Escape') setHover(null);
    else return;
    e.preventDefault();
  }

  // end labels: last non-null value of each series, nudged apart only if they would overlap
  const ends = series.map((s) => {
    let i = s.values.length - 1;
    while (i >= 0 && s.values[i] == null) i--;
    return i < 0 ? null : { i, v: s.values[i], color: s.color, name: s.name };
  });

  return (
    <div className="chart">
      <Legend series={series} kind="line" />
      <div className="chart-box" ref={ref} onPointerLeave={() => setHover(null)}
        onPointerMove={(e) => width && setHover(nearest(e.clientX))}>
        {width > 0 && (
          <svg width={width} height={HEIGHT} role="img" aria-label={label} tabIndex={0} onKeyDown={onKey}
            onBlur={() => setHover(null)}>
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
            {series.map((s) => s.values.map((v, i) => (v == null ? null : (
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
          <Tooltip x={x(hover)} width={width} title={labels[hover]}
            rows={series.map((s) => ({ name: s.name, color: s.color, value: s.values[hover] == null ? 'None' : format(s.values[hover]) }))} />
        )}
      </div>
      <DataTable labels={labels} series={series} format={format} />
    </div>
  );
}

/** Rectangle with rounded top corners only (square at the baseline). */
function topRounded(x, y, w, h, r) {
  const rr = Math.min(r, h, w / 2);
  return `M${x},${y + h}V${y + rr}Q${x},${y} ${x + rr},${y}H${x + w - rr}Q${x + w},${y} ${x + w},${y + rr}V${y + h}Z`;
}

/** Stacked columns. series: [{ name, color, values: [number] }]; the first series sits at the bottom. */
export function ColumnChart({ labels, series, format = (v) => v, label, unit = '' }) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState(null);
  const plotW = Math.max(0, width - PAD.left - PAD.right);
  const plotH = HEIGHT - PAD.top - PAD.bottom;
  const totals = labels.map((_, i) => series.reduce((sum, s) => sum + (s.values[i] || 0), 0));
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
                    const gap = isTop ? 0 : 2;                     // 2px surface gap between segments
                    const h = Math.max(0, y0 - y(base) - gap);
                    return isTop
                      ? <path key={s.name} d={topRounded(cx - barW / 2, y(base), barW, h, 4)} fill={s.color} />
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
