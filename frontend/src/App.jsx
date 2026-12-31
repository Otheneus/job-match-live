import { useEffect, useState } from 'react';
import { api, auth } from './api.js';
import { setErrorUser } from './errors.js';
import AnalyzePage from './AnalyzePage.jsx';
import ApplicationsPage from './ApplicationsPage.jsx';
import LoginPage from './LoginPage.jsx';
import FeedbackPage from './FeedbackPage.jsx';
import AdminPage from './AdminPage.jsx';

export default function App() {
  const [tab, setTab] = useState('analyze');
  const [lastTab, setLastTab] = useState('analyze');
  const [llm, setLlm] = useState(null);
  const [me, setMe] = useState(null);
  const [checking, setChecking] = useState(Boolean(auth.token()));
  // An analysis the user wants to turn into an application.
  const [draftFromAnalysis, setDraftFromAnalysis] = useState(null);

  useEffect(() => {
    api.llm().then(setLlm).catch(() => setLlm(null));
    auth.onExpired = () => setMe(null);
    if (auth.token()) {
      api.me().then(setMe).catch(() => setMe(null)).finally(() => setChecking(false));
    }
  }, []);

  useEffect(() => setErrorUser(me), [me]);

  const refreshMe = () => api.me().then(setMe).catch(() => {});

  function go(next) {
    if (next === 'feedback' && tab !== 'feedback') setLastTab(tab);
    setTab(next);
  }

  function trackAnalysis(analysis) {
    setDraftFromAnalysis(analysis);
    go('applications');
  }

  function logout() {
    auth.clear();
    setMe(null);
    setTab('analyze');
  }

  async function deleteAccount() {
    if (!confirm('Delete your account and all your analyses and applications? This cannot be undone.')) return;
    await api.deleteAccount().catch((e) => alert(e.message));
    logout();
  }

  const tabs = [['analyze', 'Analyze'], ['applications', 'Applications'], ['feedback', 'Feedback']];
  if (me?.admin) tabs.push(['admin', 'Admin']);

  return (
    <div className="app">
      <header>
        <h1>AI Job-Match Tracker</h1>
        {me && (
          <nav>
            {tabs.map(([key, label]) => (
              <button key={key} className={tab === key ? 'active' : ''} onClick={() => go(key)}>{label}</button>
            ))}
          </nav>
        )}
        {llm && (
          <span className={`llm-badge ${llm.provider}`} title="LLM used for analysis">
            {llm.provider === 'fake' ? 'offline demo mode' : `${llm.provider} · ${llm.model}`}
          </span>
        )}
        {me && (
          <span className="account">
            <span className="muted">{me.email}</span>
            <button className="small" onClick={logout}>Log out</button>
          </span>
        )}
      </header>
      {llm?.provider === 'fake' && (
        <div className="demo-banner" role="note">
          <strong>Demo mode:</strong> no LLM API key is configured right now, so analyses come from
          a built-in keyword matcher, not from Claude. Everything else (accounts, tracking, limits,
          feedback) is the real app.
        </div>
      )}
      <main>
        {checking ? (
          <p className="muted">Loading…</p>
        ) : !me ? (
          <LoginPage onSignedIn={setMe} provider={llm?.provider} />
        ) : tab === 'analyze' ? (
          <AnalyzePage onTrack={trackAnalysis} me={me} onAnalysed={refreshMe} />
        ) : tab === 'applications' ? (
          <ApplicationsPage draft={draftFromAnalysis} onDraftUsed={() => setDraftFromAnalysis(null)} />
        ) : tab === 'feedback' ? (
          <FeedbackPage fromTab={lastTab} />
        ) : (
          <AdminPage />
        )}
      </main>
      <footer>
        <a href="/swagger-ui.html">API docs (Swagger)</a>
        {me && (
          <>
            {' · '}
            <a href="#feedback" onClick={(e) => { e.preventDefault(); go('feedback'); }}>Send feedback</a>
            {' · '}
            <a href="#delete" className="danger-link" onClick={(e) => { e.preventDefault(); deleteAccount(); }}>
              Delete my account
            </a>
          </>
        )}
      </footer>
    </div>
  );
}
