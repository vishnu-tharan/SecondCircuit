import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

export default function RequestsPage() {
  const { user, refreshSession } = useAuth();
  const [query, setQuery] = useSearchParams();
  const [view, setView] = useState({ kind: 'loading' });
  const page = query.get('page') ?? '0';

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get('/api/requests', { params: { page }, signal: controller.signal })
      .then(({ data }) => setView({ kind: 'ready', results: data }))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setView({ kind: 'error', message: errorMessage(error, 'Could not load your requests.') });
      });
    return () => controller.abort();
  }, [page, refreshSession]);

  const results = view.results;

  return (
    <section className="account-panel application-panel" aria-labelledby="my-requests-heading">
      <div className="request-heading">
        <h1 id="my-requests-heading">My collection requests</h1>
        {user.role === 'USER' && <Link className="primary-link" to="/requests/new">New request</Link>}
      </div>
      {view.kind === 'loading' && <p role="status">Loading your requests.</p>}
      {view.kind === 'error' && <p className="form-error" role="alert">{view.message}</p>}
      {results && (
        <>
          {results.items.length === 0 && <p role="status">No collection requests on this page.</p>}
          <ul className="request-list">
            {results.items.map((request) => (
              <li key={request.id}>
                <div className="application-heading">
                  <Link className="text-link" to={`/requests/${encodeURIComponent(request.id)}`}>{request.requestNumber}</Link>
                  <StatusBadge status={request.status} label={request.status === 'PENDING' ? 'Pending' : undefined} />
                </div>
                <p>{request.centerName} · {request.collectionMethod === 'PICKUP' ? 'Pickup' : 'Drop-off'}</p>
                <p>Preferred date <time dateTime={request.preferredDate}>{request.preferredDate}</time></p>
              </li>
            ))}
          </ul>
          {(results.totalPages > 1 || results.page > 0) && (
            <nav className="directory-actions" aria-label="Request pages">
              <button className="secondary-button" type="button" disabled={results.page === 0}
                onClick={() => setQuery({ page: results.page - 1 })}>Previous</button>
              <span>Page {results.page + 1}</span>
              <button className="secondary-button" type="button" disabled={results.page + 1 >= results.totalPages}
                onClick={() => setQuery({ page: results.page + 1 })}>Next</button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
