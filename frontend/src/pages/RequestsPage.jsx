import { useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

export default function RequestsPage({ assigned = false }) {
  const { user, refreshSession } = useAuth();
  const [query, setQuery] = useSearchParams();
  const { search } = useLocation();
  const [view, setView] = useState({ kind: 'loading' });
  const page = query.get('page') ?? '0';
  const status = assigned ? query.get('status') ?? 'PENDING' : 'ALL';

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get('/api/requests', {
      params: { page, assigned, status: status === 'ALL' ? undefined : status }, signal: controller.signal,
    })
      .then(({ data }) => setView({ kind: 'ready', results: data }))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setView({ kind: 'error', message: errorMessage(error, 'Could not load collection requests.') });
      });
    return () => controller.abort();
  }, [assigned, page, status, refreshSession]);

  const results = view.results;

  function changePage(nextPage) {
    const next = new URLSearchParams(query);
    next.set('page', nextPage);
    setQuery(next);
  }

  return (
    <section className="account-panel application-panel" aria-labelledby="my-requests-heading">
      <div className="request-heading">
        <h1 id="my-requests-heading">{assigned ? 'Center collection requests' : 'My collection requests'}</h1>
        {!assigned && user.role === 'USER' && <Link className="primary-link" to="/requests/new">New request</Link>}
      </div>
      {assigned && (
        <div className="account-form request-filter">
          <label>Show requests<select value={status} onChange={(event) => setQuery({ status: event.target.value })}>
            <option value="PENDING">Incoming</option>
            <option value="ACCEPTED">Accepted</option>
            <option value="SCHEDULED">Scheduled</option>
            <option value="RECEIVED">Received</option>
            <option value="PROCESSING">Processing</option>
            <option value="COMPLETED">Completed</option>
            <option value="ALL">All requests</option>
          </select></label>
        </div>
      )}
      {view.kind === 'loading' && <p role="status">Loading collection requests.</p>}
      {view.kind === 'error' && <p className="form-error" role="alert">{view.message}</p>}
      {results && (
        <>
          {results.items.length === 0 && <p role="status">No collection requests on this page.</p>}
          <ul className="request-list">
            {results.items.map((request) => (
              <li key={request.id}>
                <div className="application-heading">
                  <Link className="text-link" to={`/requests/${encodeURIComponent(request.id)}`}
                    state={assigned ? { centerRequestsQuery: search } : undefined}>{request.requestNumber}</Link>
                  <StatusBadge status={request.status} label={request.status === 'PENDING' ? 'Pending' : undefined} />
                </div>
                <p>{request.centerName} · {request.collectionMethod === 'PICKUP' ? 'Pickup' : 'Drop-off'}</p>
                <p>Preferred date <time dateTime={request.preferredDate}>{request.preferredDate}</time></p>
                {request.scheduledDate && <p>Scheduled date <time dateTime={request.scheduledDate}>{request.scheduledDate}</time></p>}
              </li>
            ))}
          </ul>
          {(results.totalPages > 1 || results.page > 0) && (
            <nav className="directory-actions" aria-label="Request pages">
              <button className="secondary-button" type="button" disabled={results.page === 0}
                onClick={() => changePage(results.page - 1)}>Previous</button>
              <span>Page {results.page + 1}</span>
              <button className="secondary-button" type="button" disabled={results.page + 1 >= results.totalPages}
                onClick={() => changePage(results.page + 1)}>Next</button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
