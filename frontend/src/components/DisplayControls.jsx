import { useState } from 'react';
import { AArrowDown, AArrowUp, Moon, Sun } from 'lucide-react';
import { TEXT_SIZES, currentTextSize, currentTheme, saveTextSize, saveTheme } from '../display';
import './DisplayControls.css';

// Theme switch and smaller/larger text, at the bottom of the sidebar
export default function DisplayControls() {
  const [theme, setTheme] = useState(currentTheme);
  const [size, setSize] = useState(currentTextSize);
  const dark = theme === 'dark';
  const step = TEXT_SIZES.indexOf(size);

  function toggleTheme() {
    const next = dark ? 'light' : 'dark';
    saveTheme(next);
    setTheme(next);
  }

  function changeSize(by) {
    const next = TEXT_SIZES[step + by];
    saveTextSize(next);
    setSize(next);
  }

  return (
    <div className="display" role="group" aria-label="Display settings">
      <button type="button" className="icon-btn" onClick={toggleTheme}
        aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'} title={dark ? 'Light mode' : 'Dark mode'}>
        {dark ? <Sun size={18} aria-hidden="true" /> : <Moon size={18} aria-hidden="true" />}
      </button>
      <div className="display-size">
        <button type="button" className="icon-btn" onClick={() => changeSize(-1)} disabled={step === 0}
          aria-label="Smaller text" title="Smaller text">
          <AArrowDown size={18} aria-hidden="true" />
        </button>
        <output className="display-value" aria-live="polite" aria-label={`Text size ${size}%`}>{size}%</output>
        <button type="button" className="icon-btn" onClick={() => changeSize(1)} disabled={step === TEXT_SIZES.length - 1}
          aria-label="Larger text" title="Larger text">
          <AArrowUp size={18} aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
