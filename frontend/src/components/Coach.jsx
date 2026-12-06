import { useState } from 'react';
import { Compass, Loader2 } from 'lucide-react';
import { api } from '../api';
import { Loading } from './ui';
import { AIError, AIPrivacyNote, SentData } from './AI';

const STATUS = {
  ready: { label: 'Meets every rule', className: 'tag--active' },
  working: { label: 'Working towards it', className: '' },
  'top-grade': { label: 'Top grade', className: '' },
  inactive: { label: 'Deactivated', className: 'tag--off' },
};

// "Your path to promotion" panel. Java works out the gaps and the plan.
export default function PromotionCoach() {
  const [plan, setPlan] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      setPlan(await api.myCoach());
    } catch (err) {
      setPlan(null);
      setError(err);
    } finally {
      setLoading(false);
    }
  }

  const status = plan && (STATUS[plan.status] || STATUS.working);

  return (
    <section className="panel" aria-labelledby="coach-h">
      <div className="panel-head">
        <div>
          <h2 id="coach-h"><Compass size={18} aria-hidden="true" /> Your path to promotion</h2>
          <p>What is left before your next step, and a plan to get there</p>
        </div>
        <button type="button" className="btn btn--sm" onClick={load} disabled={loading}>
          {loading ? <Loader2 size={15} className="spin" aria-hidden="true" /> : <Compass size={15} aria-hidden="true" />}
          {plan ? 'Refresh plan' : 'Show my plan'}
        </button>
      </div>
      <div className="panel-body">
        {loading ? <Loading rows={3} label="Building the plan, up to 15 seconds" /> : error ? <AIError error={error} /> : !plan ? (
          <AIPrivacyNote>
            Only performance data is sent to the AI, never names, gender, age or race. HR still makes every promotion decision.
          </AIPrivacyNote>
        ) : (
          <div className="stack" style={{ gap: 'var(--space-md)' }}>
            <div className="row row--wrap" style={{ gap: 'var(--space-xs) var(--space-sm)' }}>
              <span className="muted">{plan.status === 'top-grade' ? 'Where you are' : 'Next step'}</span>
              <b>{plan.goal}</b>
              <span className={`tag ${status.className}`}>{status.label}</span>
              {plan.monthsToGo > 0 && (
                <span className="small muted">earliest in about {plan.monthsToGo} month{plan.monthsToGo === 1 ? '' : 's'}</span>
              )}
            </div>

            <p className="ai-lead">{plan.summary}</p>

            <div>
              <h3 className="list-title">The plan</h3>
              <ol className="steps">
                {plan.steps.map((s) => (
                  <li key={s.title}>
                    <div>
                      <div className="step-title">{s.title}</div>
                      <div className="step-detail">{s.detail}</div>
                    </div>
                  </li>
                ))}
              </ol>
            </div>

            {plan.gaps.length > 0 && (
              <div>
                <h3 className="list-title">Still missing, from the promotion rules</h3>
                <ul className="points">{plan.gaps.map((g) => <li key={g.area}><b>{g.area}:</b> {g.detail}</li>)}</ul>
              </div>
            )}

            <SentData>{plan.anonymisedProfile}</SentData>
          </div>
        )}
      </div>
    </section>
  );
}
