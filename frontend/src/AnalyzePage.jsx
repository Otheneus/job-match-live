import { useEffect, useState } from 'react';
import { api } from './api.js';

export function ScoreBadge({ score }) {
  if (score == null) return <span className="score none">–</span>;
  const level = score >= 75 ? 'high' : score >= 50 ? 'mid' : 'low';
  return <span className={`score ${level}`}>{score}</span>;
}

function AnalysisResult({ a, onTrack, onDelete }) {
  return (
    <section className="card result">
      <div className="result-head">
        <ScoreBadge score={a.score} />
        <div>
          <h2>{a.jobTitle || 'Untitled role'}{a.company ? ` · ${a.company}` : ''}</h2>
          <p className="muted">
            Requirement coverage {a.coverage}% · model score {a.llmScore} · {a.provider} ({a.model}) ·{' '}
            {new Date(a.createdAt).toLocaleString()}
          </p>
        </div>
      </div>
      {a.summary && <p>{a.summary}</p>}

      <h3>Requirements</h3>
      <table>
        <thead>
          <tr><th></th><th>Requirement</th><th>Type</th><th>Evidence in CV</th></tr>
        </thead>
        <tbody>
          {a.requirements.map((r) => (
            <tr key={r.name} className={r.matched ? 'ok' : 'miss'}>
              <td>{r.matched ? '✔' : '✘'}</td>
              <td>{r.name}</td>
              <td><span className={`tag ${r.importance.toLowerCase()}`}>{r.importance}</span></td>
              <td className="muted">{r.evidence}</td>
            </tr>
          ))}
        </tbody>
      </table>

      {a.missingSkills.length > 0 && (
        <>
          <h3>Missing skills</h3>
          <div className="chips">
            {a.missingSkills.map((s) => <span key={s} className="chip">{s}</span>)}
          </div>
        </>
      )}

      {a.suggestions.length > 0 && (
        <>
          <h3>Suggested CV edits</h3>
          <ul>
            {a.suggestions.map((s, i) => (
              <li key={i}><strong>{s.section}:</strong> {s.suggestion}</li>
            ))}
          </ul>
        </>
      )}

      <div className="actions">
        <button className="primary" onClick={() => onTrack(a)}>Track as application</button>
        <button className="danger" onClick={() => onDelete(a.id)}>Delete</button>
      </div>
    </section>
  );
}

export default function AnalyzePage({ onTrack, me, onAnalysed }) {
  const [jobText, setJobText] = useState('');
  const [cvText, setCvText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [current, setCurrent] = useState(null);
  const [history, setHistory] = useState([]);

  const loadHistory = () => api.analyses().then(setHistory).catch((e) => setError(e.message));
  useEffect(() => { loadHistory(); }, []);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const a = await api.analyze(jobText, cvText);
      setCurrent(a);
      loadHistory();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
      onAnalysed?.();
    }
  }

  async function open(id) {
    try {
      const a = await api.analysis(id);
      setCurrent(a);
      setJobText(a.jobText);
      setCvText(a.cvText);
    } catch (err) {
      setError(err.message);
    }
  }

  async function remove(id) {
    if (!confirm('Delete this analysis?')) return;
    await api.deleteAnalysis(id).catch((e) => setError(e.message));
    if (current?.id === id) setCurrent(null);
    loadHistory();
  }

  return (
    <div className="grid">
      <div>
        <form className="card" onSubmit={submit}>
          <label>
            Job posting
            <textarea value={jobText} onChange={(e) => setJobText(e.target.value)} rows={10}
                      placeholder="Paste the full job posting here" required />
          </label>
          <label>
            Your CV
            <textarea value={cvText} onChange={(e) => setCvText(e.target.value)} rows={10}
                      placeholder="Paste your CV as plain text" required />
          </label>
          <button className="primary" disabled={busy || me?.analysesLeftToday === 0}>
            {busy ? 'Analysing…' : 'Analyse match'}
          </button>
          {me && me.dailyLimit > 0 && (
            <span className="muted quota">{me.analysesLeftToday} of {me.dailyLimit} analyses left in the last 24 h</span>
          )}
          {error && <p className="error">{error}</p>}
        </form>
        {current && <AnalysisResult a={current} onTrack={onTrack} onDelete={remove} />}
      </div>

      <aside className="card">
        <h3>Past analyses</h3>
        {history.length === 0 && <p className="muted">None yet.</p>}
        <ul className="history">
          {history.map((h) => (
            <li key={h.id} onClick={() => open(h.id)} className={current?.id === h.id ? 'selected' : ''}>
              <ScoreBadge score={h.score} />
              <span>
                {h.jobTitle || 'Untitled'}
                <small className="muted">{new Date(h.createdAt).toLocaleDateString()}</small>
              </span>
            </li>
          ))}
        </ul>
      </aside>
    </div>
  );
}
