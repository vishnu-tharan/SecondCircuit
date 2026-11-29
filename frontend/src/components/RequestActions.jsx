import { useState } from 'react';
import { errorMessage, sendWithCsrf } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function RequestActions({ request, onUpdate }) {
  const { refreshSession } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  if (!request.canCancel) return null;

  async function cancel(event) {
    event.preventDefault();
    if (busy || !window.confirm('Cancel this collection request?')) return;
    const reason = new FormData(event.currentTarget).get('reason').trim();
    setBusy(true);
    setError('');
    try {
      const { data } = await sendWithCsrf('patch', `/api/requests/${encodeURIComponent(request.summary.id)}/cancel`, { reason });
      onUpdate(data);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else setError(errorMessage(error, 'Could not cancel this request.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="account-form request-cancel" onSubmit={cancel}>
      <label>Cancellation reason (optional)<textarea name="reason" rows={2} maxLength={500} /></label>
      {error && <p className="form-error" role="alert">{error}</p>}
      <button className="secondary-button" type="submit" disabled={busy}>{busy ? 'Cancelling request.' : 'Cancel request'}</button>
    </form>
  );
}
