import { useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import { dayInSriLanka } from '../components/RequestTimeline.jsx';
import StatusBadge, { requestStatusLabels } from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

export default function RequestsPage({ assigned = false, admin = false }) {
  const { user, refreshSession } = useAuth();
  const [query, setQuery] = useSearchParams();
  const { search } = useLocation();
  const [view, setView] = useState({ kind: 'loading' });
  const page = query.get('page') ?? '0';
  const defaultStatus = assigned ? 'PENDING' : 'ALL';
  const status = query.get('status') ?? defaultStatus;
  const term = query.get('search') ?? '';
  const from = query.get('from') ?? '';
  const to = query.get('to') ?? '';
  const [attempt, setAttempt] = useState(0);
  const [dateError, setDateError] = useState('');
  const basePath = admin ? '/admin/requests' : assigned ? '/center-requests' : '/requests';

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get('/api/requests', {
      params: { page, assigned, status: status === 'ALL' ? undefined : status,
        search: term || undefined, from: from || undefined, to: to || undefined },
      signal: controller.signal,
    })
      .then(({ data }) => setView({ kind: 'ready', results: data }))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setView({ kind: 'error', message: errorMessage(error, 'Could not load collection requests.') });
      });
    return () => controller.abort();
  }, [assigned, page, status, term, from, to, attempt, refreshSession]);

  const results = view.results;
  const filtered = Boolean(term || from || to || status !== 'ALL');

  function applyFilters(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    if (form.get('from') && form.get('to') && form.get('from') > form.get('to')) {
      setDateError('The end date must be on or after the start date.');
      return;
    }
    setDateError('');
    const next = new URLSearchParams();
    next.set('status', form.get('status'));
    for (const name of ['search', 'from', 'to']) {
      const value = form.get(name).trim();
      if (value) next.set(name, value);
    }
    setQuery(next);
  }

  function changePage(nextPage) {
    const next = new URLSearchParams(query);
    next.set('page', nextPage);
    setQuery(next);
  }

  return (
    <section className="account-panel application-panel request-results" aria-labelledby="my-requests-heading">
      <div className="request-heading">
        <h1 id="my-requests-heading">{admin ? 'All collection requests' : assigned ? 'Center collection requests' : 'My collection requests'}</h1>
        {user.role === 'USER' && <Link className="primary-link" to="/requests/new">New request</Link>}
      </div>
      <form className="account-form request-filter" key={JSON.stringify([term, status, from, to, basePath])} onSubmit={applyFilters} aria-label="Filter requests">
        <div className="request-filter-fields">
          <label>Request number or center<input name="search" type="search" maxLength={100} defaultValue={term} /></label>
          <label>Status<select name="status" defaultValue={status}>
            <option value="ALL">All statuses</option>
            {Object.entries(requestStatusLabels).map(([value, label]) =>
              <option key={value} value={value}>{assigned && value === 'PENDING' ? 'Incoming' : label}</option>
            )}
          </select></label>
          <label>Submitted from<input name="from" type="date" defaultValue={from} min="0001-01-01" max="9999-12-31"
            onChange={() => setDateError('')} /></label>
          <label>Submitted through<input name="to" type="date" defaultValue={to} min="0001-01-01" max="9999-12-31"
            onChange={() => setDateError('')} aria-invalid={Boolean(dateError)}
            aria-describedby={dateError ? 'request-date-error' : undefined} /></label>
        </div>
        {dateError && <p id="request-date-error" className="form-error" role="alert">{dateError}</p>}
        <div className="directory-actions">
          <button className="primary-link" type="submit">Apply filters</button>
          <button className="secondary-button" type="button" onClick={(event) => {
            event.currentTarget.form.reset();
            setDateError('');
            setQuery({ status: 'ALL' });
          }}>Clear filters</button>
        </div>
      </form>
      {view.kind === 'loading' && <p role="status">Loading collection requests.</p>}
      {view.kind === 'error' && <><p className="form-error" role="alert">{view.message}</p>
        <button className="secondary-button" type="button" onClick={() => setAttempt((value) => value + 1)}>Try again</button></>}
      {results && (
        <>
          {results.items.length === 0 && <p role="status">{results.page > 0 ? 'No collection requests on this page.'
            : filtered ? 'No collection requests match these filters.' : 'No collection requests yet.'}</p>}
          <ul className="request-list" aria-label="Collection request results">
            {results.items.map((request) => (
              <li key={request.id}>
                <div className="application-heading">
                  <Link className="text-link" to={`${admin ? '/admin/requests' : '/requests'}/${encodeURIComponent(request.id)}`}
                    state={{ requestList: { pathname: basePath, search } }}>{request.requestNumber}</Link>
                  <StatusBadge status={request.status} label={requestStatusLabels[request.status]} />
                </div>
                <p>{request.centerName} · {request.collectionMethod === 'PICKUP' ? 'Pickup' : 'Drop-off'}</p>
                <p>Preferred date <time dateTime={request.preferredDate}>{request.preferredDate}</time></p>
                <p>Submitted <time dateTime={request.createdAt}>{dayInSriLanka(new Date(request.createdAt))}</time></p>
                {request.scheduledDate && <p>Scheduled date <time dateTime={request.scheduledDate}>{request.scheduledDate}</time></p>}
              </li>
            ))}
          </ul>
          {(results.totalPages > 1 || results.page > 0) && (
            <nav className="directory-actions" aria-label="Request pages">
              <button className="secondary-button" type="button" disabled={results.page === 0}
                onClick={() => changePage(results.page - 1)}>Previous</button>
              <span aria-live="polite">Page {results.page + 1}{results.totalPages > results.page ? ` of ${results.totalPages}` : ''}</span>
              <button className="secondary-button" type="button" disabled={results.page + 1 >= results.totalPages}
                onClick={() => changePage(results.page + 1)}>Next</button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
