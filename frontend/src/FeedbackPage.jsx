import { useState } from 'react';
import { api } from './api.js';

export default function FeedbackPage({ fromTab }) {
  const [rating, setRating] = useState(null);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState(null);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.feedback(rating, message, fromTab);
      setSent(true);
      setMessage('');
      setRating(null);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="card feedback" onSubmit={submit}>
      <h3>Tell me what to improve</h3>
      <p className="muted">
        What was useful, what was wrong or confusing, what is missing? I read every message and
        ship the most requested changes.
      </p>
      <div className="rating" role="radiogroup" aria-label="How useful is the app?">
        <span className="muted">How useful is it?</span>
        {[1, 2, 3, 4, 5].map((n) => (
          <button key={n} type="button" className={rating === n ? 'active' : ''} aria-pressed={rating === n}
                  onClick={() => setRating(rating === n ? null : n)}>
            {n}
          </button>
        ))}
      </div>
      <label>
        Your feedback
        <textarea value={message} onChange={(e) => { setMessage(e.target.value); setSent(false); }}
                  rows={6} maxLength={4000} required
                  placeholder="e.g. the score felt too low because…, I wish I could upload a PDF…" />
      </label>
      <button className="primary" disabled={busy}>{busy ? 'Sending…' : 'Send feedback'}</button>
      {sent && <p className="ok-text">Thank you! Your feedback was saved.</p>}
      {error && <p className="error">{error}</p>}
    </form>
  );
}
