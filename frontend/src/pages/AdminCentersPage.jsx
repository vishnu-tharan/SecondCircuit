import { useEffect, useState } from 'react';
import api, { errorMessage, sendWithCsrf } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const decisionMessages = {
  approve: 'Center approved.',
  reject: 'Application rejected.',
  suspend: 'Center suspended.',
  reactivate: 'Center reactivated.',
};

const serviceNames = {
  REPAIR: 'Repair',
  REUSE: 'Reuse',
  RECYCLING: 'Recycling',
  TRANSFER_FOR_TREATMENT: 'Transfer for specialized treatment',
};

function formatLabel(value) {
  if (serviceNames[value]) return serviceNames[value];
  const label = value.toLowerCase().replaceAll('_', ' ');
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function listNames(values) {
  return values.map(formatLabel).join(', ');
}

function ReviewDetails({ review, busy, decide }) {
  const { center, approvalIncomplete } = review;
  const pending = center.verificationStatus === 'PENDING';
  const collectionMethods = [center.pickupAvailable && 'Pickup', center.dropOffAvailable && 'Drop-off'].filter(Boolean);

  function reject(event) {
    event.preventDefault();
    const reason = new FormData(event.currentTarget).get('reason').trim();
    if (!reason) {
      decide(center, 'reject', null);
      return;
    }
    decide(center, 'reject', { reason });
  }

  return (
    <details className="admin-review">
      <summary>
        <span className="admin-review-title">
          <strong>{center.name}</strong>
          <StatusBadge status={approvalIncomplete ? 'APPROVAL_INCOMPLETE' : center.verificationStatus} />
        </span>
      </summary>
      <dl className="review-details">
        <div><dt>Location</dt><dd>{center.address} · {center.town}, {center.district}</dd></div>
        <div><dt>Contact person</dt><dd>{center.contactPerson}</dd></div>
        <div><dt>Email</dt><dd>{center.email}</dd></div>
        <div><dt>Phone</dt><dd>{center.phone}</dd></div>
        <div><dt>Opening hours</dt><dd>{center.openingHours}</dd></div>
        <div><dt>Accepted devices</dt><dd>{listNames(center.acceptedCategories)}</dd></div>
        <div><dt>Services</dt><dd>{listNames(center.services)}</dd></div>
        <div><dt>Collection methods</dt><dd>{collectionMethods.join(', ')}</dd></div>
        <div><dt>Registration reference</dt><dd>{review.registrationReference || 'None provided'}</dd></div>
        <div><dt>Description</dt><dd>{center.description}</dd></div>
        {center.verificationNotes && <div><dt>Review reason</dt><dd>{center.verificationNotes}</dd></div>}
      </dl>
      {pending && <>
        {approvalIncomplete && <p>Complete the operator access update to activate this center.</p>}
        <button className="primary-link" type="button" disabled={busy} onClick={() => decide(center, 'approve')}>
          {approvalIncomplete ? 'Complete approval' : 'Approve center'}
        </button>
        <form className="account-form admin-rejection" onSubmit={reject}>
          <label>Reason for rejection<textarea name="reason" rows={2} maxLength={500} required /></label>
          <button className="secondary-button" type="submit" disabled={busy}>Reject application</button>
        </form>
      </>}
      {center.verificationStatus === 'APPROVED' && center.active && (
        <button className="secondary-button" type="button" disabled={busy} onClick={() => decide(center, 'suspend')}>
          Suspend center
        </button>
      )}
      {center.verificationStatus === 'SUSPENDED' && (
        <button className="primary-link" type="button" disabled={busy} onClick={() => decide(center, 'reactivate')}>
          Reactivate center
        </button>
      )}
    </details>
  );
}

export default function AdminCentersPage() {
  const { refreshSession } = useAuth();
  const [query, setQuery] = useState({ page: 0 });
  const [results, setResults] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    api.get('/api/admin/centers', { params: query, signal: controller.signal })
      .then(({ data }) => setResults(data))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setError(errorMessage(error, 'Could not load center applications.'));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [query, refreshSession]);

  function load(page) {
    setLoading(true);
    setError('');
    setMessage('');
    setQuery({ page });
  }

  async function decide(center, action, body) {
    if (busy) return;
    if (action === 'reject' && !body?.reason) {
      setError('Enter a reason for rejecting this application.');
      setMessage('');
      return;
    }
    if (action === 'suspend' && !window.confirm(`Suspend ${center.name}?`)) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const { data } = await sendWithCsrf('patch', `/api/admin/centers/${encodeURIComponent(center.id)}/${action}`, body);
      setResults((current) => ({ ...current, items: current.items.map((review) => review.center.id === center.id ? data : review) }));
      setMessage(decisionMessages[action]);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        const fields = Object.values(error.response?.data?.fields ?? {});
        setError(fields.length ? fields.join('. ') : errorMessage(error, 'Could not update the application.'));
        if ([409, 503].includes(error.response?.status)) setQuery({ page: query.page });
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="account-panel admin-panel" aria-labelledby="review-centers-heading">
      <h1 id="review-centers-heading">Recycling centers</h1>
      {loading && <p role="status">Loading center applications.</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="form-success" role="status">{message}</p>}
      {!loading && results && <>
        {results.items.length === 0 && <p>No center applications have been submitted.</p>}
        <ul className="admin-list">
          {results.items.map((review) => <li key={review.center.id}><ReviewDetails review={review} busy={busy} decide={decide} /></li>)}
        </ul>
        {results.totalPages > 1 && <nav className="admin-actions admin-pages" aria-label="Center application pages">
          <button className="secondary-button" type="button" disabled={busy || results.page === 0}
            onClick={() => load(results.page - 1)}>Previous</button>
          <span>Page {results.page + 1} of {results.totalPages}</span>
          <button className="secondary-button" type="button" disabled={busy || results.page + 1 >= results.totalPages}
            onClick={() => load(results.page + 1)}>Next</button>
        </nav>}
      </>}
    </section>
  );
}
