import { useEffect, useState } from 'react';
import { api } from './api.js';

const ROWS = [
  ['Sign-ups', 'signups'],
  ['Active users', 'activeUsers'],
  ['Analyses run', 'analyses'],
  ['Analyses failed', 'failedAnalyses'],
  ['Rate-limited', 'rateLimited'],
  ['Applications tracked', 'applications'],
  ['Feedback', 'feedback'],
  ['Server errors', 'serverErrors'],
  ['Browser errors', 'clientErrors'],
];

/** Small bar chart of one daily series, drawn with plain divs. */
function Bars({ days, field, label }) {
  const max = Math.max(1, ...days.map((d) => d[field]));
  return (
    <div className="bars-block">
      <div className="bars-title">{label}</div>
      <div className="bars" role="img" aria-label={`${label}, last 30 days`}>
        {days.map((d) => (
          <div key={d.day} className="bar" title={`${d.day}: ${d[field]}`}
               style={{ height: `${(d[field] / max) * 100}%` }} />
        ))}
      </div>
      <div className="bars-axis muted"><span>{days[0]?.day}</span><span>{days[days.length - 1]?.day}</span></div>
    </div>
  );
}

export default function AdminPage() {
  const [stats, setStats] = useState(null);
  const [feedback, setFeedback] = useState([]);
  const [error, setError] = useState(null);

  useEffect(() => {
    api.adminStats().then(setStats).catch((e) => setError(e.message));
    api.adminFeedback().then(setFeedback).catch((e) => setError(e.message));
  }, []);

  if (error) return <p className="error">{error}</p>;
  if (!stats) return <p className="muted">Loading…</p>;

  return (
    <div>
      <div className="card">
        <h3 style={{ marginTop: 0 }}>Usage · {stats.totalUsers} accounts</h3>
        <table>
          <thead><tr><th></th><th>24 h</th><th>7 days</th><th>30 days</th></tr></thead>
          <tbody>
            {ROWS.map(([label, key]) => (
              <tr key={key}>
                <td>{label}</td>
                <td>{stats[key].d1}</td>
                <td>{stats[key].d7}</td>
                <td>{stats[key].d30}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="muted" style={{ fontSize: '0.8rem' }}>
          Active user = signed-in user with any recorded action in the window. Times are UTC.
        </p>
      </div>

      <div className="card charts">
        <Bars days={stats.daily} field="activeUsers" label="Daily active users" />
        <Bars days={stats.daily} field="signups" label="Sign-ups per day" />
        <Bars days={stats.daily} field="analyses" label="Analyses per day" />
      </div>

      <div className="card">
        <h3 style={{ marginTop: 0 }}>Feedback ({feedback.length})</h3>
        {feedback.length === 0 && <p className="muted">None yet.</p>}
        <ul className="feedback-list">
          {feedback.map((f) => (
            <li key={f.id}>
              <div className="muted">
                {new Date(f.createdAt).toLocaleString()} · user {f.userId ?? 'deleted'}
                {f.page && ` · ${f.page}`}
                {f.rating && ` · ${f.rating}/5`}
              </div>
              <div className="notes">{f.message}</div>
            </li>
          ))}
        </ul>
      </div>

      <div className="card">
        <h3 style={{ marginTop: 0 }}>Recent errors</h3>
        {stats.recentErrors.length === 0 && <p className="muted">None.</p>}
        <ul className="feedback-list">
          {stats.recentErrors.map((e, i) => (
            <li key={i}><span className="muted">{new Date(e.at).toLocaleString()} · {e.type}</span> {e.detail}</li>
          ))}
        </ul>
      </div>
    </div>
  );
}
