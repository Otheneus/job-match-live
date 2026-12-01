// Browser error tracking. Uncaught errors go to Sentry when the server exposes a DSN, and are
// always counted on the admin page via /api/client-errors (max 5 per page load, signed-in only).
import * as Sentry from '@sentry/browser';
import { api, auth } from './api.js';

let reported = 0;

function report(message) {
  if (!auth.token() || reported >= 5) return;
  reported += 1;
  api.clientError(String(message).slice(0, 300)).catch(() => {});
}

export async function initErrorTracking() {
  window.addEventListener('error', (e) => report(e.message || 'error'));
  window.addEventListener('unhandledrejection', (e) => report(e.reason?.message || e.reason || 'unhandled rejection'));
  try {
    const cfg = await api.config();
    if (cfg?.sentryDsn) {
      Sentry.init({ dsn: cfg.sentryDsn, environment: cfg.environment, sendDefaultPii: false });
    }
  } catch {
    // no config, no Sentry: the app still works
  }
}

export function setErrorUser(user) {
  Sentry.setUser(user ? { id: String(user.id) } : null);
}
