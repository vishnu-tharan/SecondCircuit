import { useEffect, useState } from 'react';
import api, { errorMessage, sendWithCsrf } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const roleNames = { USER: 'User', CENTER_STAFF: 'Center staff', ADMIN: 'Administrator' };

export default function AdminUsersPage() {
  const { user, refreshSession } = useAuth();
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState({ search: '', page: 0 });
  const [results, setResults] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    api.get('/api/admin/users', { params: query, signal: controller.signal })
      .then(({ data }) => setResults(data))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setError(errorMessage(error, 'Could not load user accounts.'));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [query, refreshSession]);

  function load(search, page) {
    setLoading(true);
    setError('');
    setMessage('');
    setQuery({ search, page });
  }

  async function changeStatus(account) {
    const active = !account.active;
    if (busy || (!active && !window.confirm(`Deactivate ${account.name}’s account?`))) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const { data } = await sendWithCsrf('patch', `/api/admin/users/${encodeURIComponent(account.id)}/status`, { active });
      setResults((current) => ({ ...current, items: current.items.map((item) => item.id === data.id ? data : item) }));
      setMessage(active ? 'Account activated.' : 'Account deactivated.');
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else setError(errorMessage(error, 'Could not update the account.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="account-panel admin-panel" aria-labelledby="admin-users-heading">
      <h1 id="admin-users-heading">User accounts</h1>
      <form className="account-form admin-search" onSubmit={(event) => {
        event.preventDefault();
        load(search.trim(), 0);
      }}>
        <label>Search by name or email
          <input type="search" value={search} maxLength={254} onChange={(event) => setSearch(event.target.value)} />
        </label>
        <button className="primary-link" type="submit" disabled={busy}>Search</button>
      </form>
      {loading && <p role="status">Loading user accounts.</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="form-success" role="status">{message}</p>}
      {!loading && results && <>
        {results.items.length === 0 && <p>No accounts match this search.</p>}
        <ul className="admin-list">
          {results.items.map((account) => (
            <li className="admin-user" key={account.id}>
              <div><strong>{account.name}</strong><p>{account.email}</p><p>{roleNames[account.role]}</p></div>
              <div className="admin-actions">
                <StatusBadge status={account.active ? 'ACTIVE' : 'INACTIVE'} />
                {account.id !== user.id && <button className="secondary-button" type="button"
                  onClick={() => changeStatus(account)} disabled={busy}>
                  {account.active ? 'Deactivate' : 'Activate'}
                </button>}
              </div>
            </li>
          ))}
        </ul>
        {results.totalPages > 1 && <nav className="admin-actions admin-pages" aria-label="User account pages">
          <button className="secondary-button" type="button" disabled={busy || results.page === 0}
            onClick={() => load(query.search, results.page - 1)}>Previous</button>
          <span>Page {results.page + 1} of {results.totalPages}</span>
          <button className="secondary-button" type="button" disabled={busy || results.page + 1 >= results.totalPages}
            onClick={() => load(query.search, results.page + 1)}>Next</button>
        </nav>}
      </>}
    </section>
  );
}
