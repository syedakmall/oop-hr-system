import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowUp, Loader2, MessageSquareText, RotateCcw, X } from 'lucide-react';
import { DeptLabel, ScorePill } from './ui';
import { initials } from '../utils';
import './ChatRail.css';

// Side panel with who is signed in and an AI chat
export default function ChatRail({ name, role, meta, title, placeholder, suggestions, privacy, ask }) {
  const [messages, setMessages] = useState([]);
  const [question, setQuestion] = useState('');
  const [busy, setBusy] = useState(false);
  const [open, setOpen] = useState(false); // drawer on narrow screens
  const logRef = useRef(null);
  const inputRef = useRef(null);

  // keep the newest message in view
  useEffect(() => {
    const log = logRef.current;
    if (log) log.scrollTop = log.scrollHeight;
  }, [messages, busy]);

  async function send(text) {
    const q = (text ?? question).trim();
    if (!q || busy) {
      inputRef.current?.focus();
      return;
    }
    setQuestion('');
    setMessages((m) => [...m, { from: 'me', text: q }]);
    setBusy(true);
    try {
      const answer = await ask(q);
      setMessages((m) => [...m, { from: 'ai', ...answer }]);
    } catch (err) {
      setMessages((m) => [...m, { from: 'ai', text: err.message, error: true }]);
    } finally {
      setBusy(false);
      inputRef.current?.focus();
    }
  }

  return (
    <>
      <button type="button" className="rail-toggle" aria-expanded={open} aria-controls="chat-rail"
        onClick={() => setOpen(true)}>
        <MessageSquareText size={20} aria-hidden="true" /> <span>{title}</span>
      </button>
      {open && <div className="rail-scrim" onClick={() => setOpen(false)} aria-hidden="true" />}

      <aside className={`rail ${open ? 'is-open' : ''}`} id="chat-rail" aria-label={title}
        onKeyDown={(e) => { if (e.key === 'Escape') setOpen(false); }}>
        <button type="button" className="icon-btn rail-close" aria-label="Close" onClick={() => setOpen(false)}>
          <X size={18} aria-hidden="true" />
        </button>

        <div className="rail-profile">
          <span className="rail-avatar" aria-hidden="true">{initials(name)}</span>
          <div className="rail-name">{name}</div>
          <div className="rail-role">{role}</div>
          {meta && <div className="rail-meta">{meta}</div>}
        </div>

        <div className="rail-divider">
          <span>{title}</span>
          {messages.length > 0 && (
            <button type="button" className="icon-btn" aria-label="Clear the chat" title="Clear the chat"
              onClick={() => setMessages([])}>
              <RotateCcw size={15} aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="chat-log" ref={logRef} aria-live="polite">
          {messages.length === 0 && (
            <div className="chat-empty">
              <p>Ask a question, or try one of these:</p>
              <div className="chat-suggestions">
                {suggestions.map((s) => (
                  <button key={s} type="button" onClick={() => send(s)}>{s}</button>
                ))}
              </div>
              <p className="chat-privacy">{privacy}</p>
            </div>
          )}

          {messages.map((m, i) => (m.from === 'me' ? (
            <div key={i} className="bubble bubble--me">{m.text}</div>
          ) : (
            <div key={i} className="chat-answer">
              <div className={`bubble bubble--ai ${m.error ? 'bubble--error' : ''}`}>
                <p>{m.text}</p>
                {m.people?.length > 0 && (
                  <ul className="chat-people">
                    {m.people.map((p) => (
                      <li key={p.id}>
                        <Link to={`/employees/${p.id}`}>
                          <span className="initials" aria-hidden="true">{initials(p.name)}</span>
                          <span className="chat-person">
                            <span className="chat-person-name">{p.name}</span>
                            <DeptLabel department={p.department} />
                          </span>
                          <ScorePill score={p.latestScore} meets={p.latestMeetsTarget} />
                        </Link>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
              {!m.error && (
                <div className="chat-meta">
                  AI answer
                  {m.details && (
                    <details>
                      <summary>What was used</summary>
                      <pre>{m.details}</pre>
                    </details>
                  )}
                </div>
              )}
            </div>
          )))}

          {busy && (
            <div className="bubble bubble--ai bubble--busy">
              <Loader2 size={15} className="spin" aria-hidden="true" /> Thinking
            </div>
          )}
        </div>

        <form className="chat-input" onSubmit={(e) => { e.preventDefault(); send(); }}>
          <label htmlFor="chat-q" className="visually-hidden">{title}</label>
          <input id="chat-q" ref={inputRef} value={question} maxLength={300} placeholder={placeholder}
            autoComplete="off" onChange={(e) => setQuestion(e.target.value)} />
          <button type="submit" className="chat-send" aria-label="Send" disabled={busy || !question.trim()}>
            <ArrowUp size={18} aria-hidden="true" />
          </button>
        </form>
      </aside>
    </>
  );
}
