import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { CircleAlert, CircleCheck, Info, X } from 'lucide-react';
import { prettyErrorName } from '../utils';

const ToastContext = createContext(null);

/** Wraps the app and renders toast notifications (an ink band) in the bottom-right corner. */
export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const dismiss = useCallback((id) => setToasts((list) => list.filter((t) => t.id !== id)), []);

  const push = useCallback(
    (type, title, message) => {
      const id = Date.now() + Math.random();
      setToasts((list) => [...list, { id, type, title, message }]);
      setTimeout(() => dismiss(id), type === 'error' ? 7000 : 4000);
    },
    [dismiss],
  );

  const toast = useMemo(
    () => ({
      success: (title, message) => push('success', title, message),
      info: (title, message) => push('info', title, message),
      // Shows the backend's exception name as the title, e.g. "Insufficient leave balance"
      error: (err) => push('error', prettyErrorName(err?.errorName || 'Error'), err?.message || String(err)),
    }),
    [push],
  );

  return (
    <ToastContext.Provider value={toast}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast toast--${t.type}`}>
            {t.type === 'error' ? <CircleAlert size={18} aria-hidden="true" />
              : t.type === 'success' ? <CircleCheck size={18} aria-hidden="true" />
                : <Info size={18} aria-hidden="true" />}
            <div>
              <div className="toast-title">{t.title}</div>
              {t.message && <div className="toast-msg">{t.message}</div>}
            </div>
            <button type="button" className="icon-btn" onClick={() => dismiss(t.id)} aria-label="Dismiss">
              <X size={14} aria-hidden="true" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export function useToast() {
  return useContext(ToastContext);
}
