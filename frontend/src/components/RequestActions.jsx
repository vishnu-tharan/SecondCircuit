import { useState } from 'react';
import { errorMessage, sendWithCsrf } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { todayInSriLanka } from './RequestTimeline.jsx';

export default function RequestActions({ request, onUpdate }) {
  const { refreshSession } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const actions = request.staffActions ?? [];
  const coordinatedCancellation = actions.includes('CANCEL');

  if (!request.canCancel && actions.length === 0 && !error) return null;

  async function updateRequest(action, input) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      const { data } = await sendWithCsrf('patch', `/api/requests/${encodeURIComponent(request.summary.id)}/${action}`, input);
      onUpdate(data);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        const fields = Object.values(error.response?.data?.fields ?? {});
        setError(fields.length ? fields.join('. ') : errorMessage(error, 'Could not update this request.'));
      }
    } finally {
      setBusy(false);
    }
  }

  function submitForm(event, action, confirmation) {
    event.preventDefault();
    if (busy || (confirmation && !window.confirm(confirmation))) return;
    updateRequest(action, Object.fromEntries(new FormData(event.currentTarget)));
  }

  const today = todayInSriLanka();
  const preferredDate = request.summary.preferredDate;

  return (
    <section className="request-actions">
      {error && <p className="form-error" role="alert">{error}</p>}
      {busy && <p role="status">Saving changes.</p>}
      {actions.includes('ACCEPT') && (
        <button className="primary-link" type="button" disabled={busy} onClick={() => updateRequest('accept')}>
          Accept request
        </button>
      )}
      {actions.includes('REJECT') && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'reject')}>
          <label>Reason for rejection<textarea name="reason" rows={2} maxLength={500} required /></label>
          <button className="secondary-button" type="submit" disabled={busy}>Reject request</button>
        </form>
      )}
      {actions.includes('SCHEDULE') && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'schedule')}>
          <label>Scheduled date
            <input name="scheduledDate" type="date" min={today} defaultValue={preferredDate < today ? today : preferredDate} required />
          </label>
          <label>Collection instructions (optional)<textarea name="instructions" rows={2} maxLength={500} /></label>
          <button className="primary-link" type="submit" disabled={busy}>Confirm collection date</button>
        </form>
      )}
      {(request.canCancel || coordinatedCancellation) && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'cancel', coordinatedCancellation
          ? 'Cancel this scheduled handover after coordinating with the user?' : 'Cancel this collection request?')}>
          <label>{coordinatedCancellation ? 'Coordinated cancellation reason' : 'Cancellation reason (optional)'}
            <textarea name="reason" rows={2} maxLength={500} required={coordinatedCancellation} />
          </label>
          <button className="secondary-button" type="submit" disabled={busy}>Cancel request</button>
        </form>
      )}
    </section>
  );
}
