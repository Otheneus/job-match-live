import { Fragment, useEffect, useState } from 'react';
import { api, STATUSES } from './api.js';
import { ScoreBadge } from './AnalyzePage.jsx';

const EMPTY = { company: '', role: '', link: '', notes: '', analysisId: '' };

function ApplicationForm({ initial, analyses, onSave, onCancel }) {
  const [form, setForm] = useState(initial);
  const [error, setError] = useState(null);
  useEffect(() => setForm(initial), [initial]);

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  async function submit(e) {
    e.preventDefault();
    setError(null);
    try {
      await onSave({ ...form, analysisId: form.analysisId ? Number(form.analysisId) : null });
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <form className="card app-form" onSubmit={submit}>
      <h3>{initial.id ? 'Edit application' : 'New application'}</h3>
      <div className="row">
        <label>Company<input value={form.company} onChange={set('company')} required maxLength={200} /></label>
        <label>Role<input value={form.role} onChange={set('role')} required maxLength={200} /></label>
      </div>
      <label>Link<input value={form.link || ''} onChange={set('link')} placeholder="https://…" /></label>
      <label>
        Linked analysis
        <select value={form.analysisId || ''} onChange={set('analysisId')}>
          <option value="">— none —</option>
          {analyses.map((a) => (
            <option key={a.id} value={a.id}>#{a.id} {a.jobTitle || 'Untitled'} (score {a.score})</option>
          ))}
        </select>
      </label>
      <label>Notes<textarea rows={3} value={form.notes || ''} onChange={set('notes')} /></label>
      <div className="actions">
        <button className="primary">Save</button>
        {onCancel && <button type="button" onClick={onCancel}>Cancel</button>}
      </div>
      {error && <p className="error">{error}</p>}
    </form>
  );
}

function Detail({ id, onChanged, onEdit }) {
  const [app, setApp] = useState(null);
  const [note, setNote] = useState('');
  const [error, setError] = useState(null);

  useEffect(() => { api.application(id).then(setApp).catch((e) => setError(e.message)); }, [id]);

  async function move(status) {
    setError(null);
    try {
      const updated = await api.changeStatus(id, status, note);
      setApp(updated);
      setNote('');
      onChanged();
    } catch (err) {
      setError(err.message);
    }
  }

  if (!app) return error ? <p className="error">{error}</p> : null;
  return (
    <div className="detail">
      {app.link && <p><a href={app.link} target="_blank" rel="noreferrer">{app.link}</a></p>}
      {app.notes && <p className="notes">{app.notes}</p>}
      <div className="move">
        <input value={note} onChange={(e) => setNote(e.target.value)} placeholder="Note for the status change (optional)" />
        {STATUSES.filter((s) => s !== app.status).map((s) => (
          <button key={s} onClick={() => move(s)} className={`status-btn ${s.toLowerCase()}`}>→ {s}</button>
        ))}
      </div>
      {error && <p className="error">{error}</p>}
      <ol className="timeline">
        {app.history.map((h, i) => (
          <li key={i}>
            <span className={`status ${h.to.toLowerCase()}`}>{h.to}</span>
            <span className="muted">{new Date(h.changedAt).toLocaleString()}</span>
            {h.note && <span> — {h.note}</span>}
          </li>
        ))}
      </ol>
      <button onClick={() => onEdit(app)}>Edit details</button>
    </div>
  );
}

export default function ApplicationsPage({ draft, onDraftUsed }) {
  const [filter, setFilter] = useState('');
  const [rows, setRows] = useState([]);
  const [stats, setStats] = useState(null);
  const [analyses, setAnalyses] = useState([]);
  const [open, setOpen] = useState(null);
  const [editing, setEditing] = useState(null);
  const [error, setError] = useState(null);

  const reload = () => {
    api.applications(filter).then(setRows).catch((e) => setError(e.message));
    api.stats().then(setStats).catch(() => {});
  };
  useEffect(reload, [filter]);
  useEffect(() => { api.analyses().then(setAnalyses).catch(() => {}); }, []);

  // Coming from "Track as application" on the Analyze page.
  useEffect(() => {
    if (draft) {
      setEditing({ ...EMPTY, company: draft.company || '', role: draft.jobTitle || '', analysisId: draft.id });
      onDraftUsed();
    }
  }, [draft, onDraftUsed]);

  async function save(form) {
    if (editing?.id) await api.updateApplication(editing.id, form);
    else await api.createApplication(form);
    setEditing(null);
    setOpen(null);
    reload();
  }

  async function remove(id) {
    if (!confirm('Delete this application?')) return;
    await api.deleteApplication(id).catch((e) => setError(e.message));
    if (open === id) setOpen(null);
    reload();
  }

  return (
    <div>
      <div className="toolbar">
        <div className="filters">
          <button className={filter === '' ? 'active' : ''} onClick={() => setFilter('')}>
            All {stats ? `(${stats.total})` : ''}
          </button>
          {STATUSES.map((s) => (
            <button key={s} className={filter === s ? 'active' : ''} onClick={() => setFilter(s)}>
              {s} {stats ? `(${stats.byStatus[s]})` : ''}
            </button>
          ))}
        </div>
        <button className="primary" onClick={() => setEditing(EMPTY)}>+ New application</button>
      </div>

      {editing && (
        <ApplicationForm
          initial={editing}
          analyses={analyses}
          onSave={save}
          onCancel={() => setEditing(null)}
        />
      )}
      {error && <p className="error">{error}</p>}

      <table className="apps card">
        <thead>
          <tr><th>Company</th><th>Role</th><th>Status</th><th>Match</th><th>Last change</th><th></th></tr>
        </thead>
        <tbody>
          {rows.length === 0 && (
            <tr><td colSpan={6} className="muted">No applications{filter ? ` with status ${filter}` : ''}.</td></tr>
          )}
          {rows.map((r) => (
            <Fragment key={r.id}>
              <tr className="clickable" onClick={() => setOpen(open === r.id ? null : r.id)}>
                <td>{r.company}</td>
                <td>{r.role}</td>
                <td><span className={`status ${r.status.toLowerCase()}`}>{r.status}</span></td>
                <td><ScoreBadge score={r.analysisScore} /></td>
                <td className="muted">{new Date(r.statusChangedAt).toLocaleDateString()}</td>
                <td>
                  <button className="danger small" onClick={(e) => { e.stopPropagation(); remove(r.id); }}>✕</button>
                </td>
              </tr>
              {open === r.id && (
                <tr>
                  <td colSpan={6}>
                    <Detail
                      id={r.id}
                      onChanged={reload}
                      onEdit={(app) => setEditing({
                        id: app.id, company: app.company, role: app.role, link: app.link || '',
                        notes: app.notes || '', analysisId: app.analysisId || '',
                      })}
                    />
                  </td>
                </tr>
              )}
            </Fragment>
          ))}
        </tbody>
      </table>
    </div>
  );
}
