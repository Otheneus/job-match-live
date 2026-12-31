import { useState } from 'react';
import { api, auth } from './api.js';

export default function LoginPage({ onSignedIn, provider }) {
  const [mode, setMode] = useState('signup');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const r = mode === 'signup' ? await api.signup(email, password) : await api.login(email, password);
      auth.save(r.token);
      onSignedIn(r.user);
    } catch (err) {
      if (err.reason === 'EMAIL_TAKEN') setMode('login');
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="login">
      <div className="card intro">
        <h2>Is this job a good match for your CV?</h2>
        <p>
          Paste a job posting and your CV. The app lists the job's requirements, checks each one
          against your CV, scores the fit from 0 to 100, and suggests concrete CV edits. Then
          track the application from <em>applied</em> to <em>offer</em>.
          {provider === 'fake' && ' Right now the matching is done by a simple keyword matcher; with an API key it uses Claude.'}
          {provider && provider !== 'fake' && ' The matching is done by Claude, an LLM.'}
        </p>
        <p className="muted">
          Free for students. Your CVs and analyses are visible only to you, and you can delete your
          account and all its data at any time.
        </p>
      </div>
      <form className="card" onSubmit={submit}>
        <div className="filters">
          <button type="button" className={mode === 'signup' ? 'active' : ''} onClick={() => setMode('signup')}>
            Create account
          </button>
          <button type="button" className={mode === 'login' ? 'active' : ''} onClick={() => setMode('login')}>
            Log in
          </button>
        </div>
        <label>
          E-mail
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoComplete="email" />
        </label>
        <label>
          Password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required
                 minLength={mode === 'signup' ? 8 : undefined} maxLength={72}
                 autoComplete={mode === 'signup' ? 'new-password' : 'current-password'} />
          {mode === 'signup' && <small className="muted">At least 8 characters.</small>}
        </label>
        <button className="primary" disabled={busy}>
          {busy ? '…' : mode === 'signup' ? 'Create account' : 'Log in'}
        </button>
        {error && <p className="error">{error}</p>}
      </form>
    </div>
  );
}
