import { useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import CenterCard from '../components/CenterCard.jsx';
import { sriLankaDistricts } from '../districts.js';

export default function CentersPage() {
  const [filters, setFilters] = useSearchParams();
  const { search } = useLocation();
  const [categories, setCategories] = useState([]);
  const [view, setView] = useState({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    api.get('/api/categories', { signal: controller.signal })
      .then(({ data }) => setCategories(data))
      .catch(() => {
        if (!controller.signal.aborted) setCategories([]);
      });
    return () => controller.abort();
  }, [attempt]);

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get('/api/centers', { params: filters, signal: controller.signal })
      .then(({ data }) => setView({ kind: 'ready', results: data }))
      .catch((error) => {
        if (controller.signal.aborted) return;
        const message = error.response?.status === 400
          ? 'Check the search filters and try again.'
          : errorMessage(error, 'Could not load the directory. Try again.');
        setView({ kind: 'error', message });
      });
    return () => controller.abort();
  }, [filters, attempt]);

  function searchCenters(event) {
    event.preventDefault();
    const next = new URLSearchParams();
    for (const [name, value] of new FormData(event.currentTarget)) {
      if (value.trim()) next.set(name, value.trim());
    }
    setFilters(next);
  }

  function changePage(page) {
    const next = new URLSearchParams(filters);
    if (page === 0) next.delete('page');
    else next.set('page', page);
    setFilters(next);
  }

  const results = view.results;

  return (
    <main className="page-width directory-page">
      <header className="information-intro">
        <h1>Recycling centers</h1>
        <p>Find a center that accepts your devices and check its handover options before visiting.</p>
      </header>

      <form key={search} className="account-form directory-filters" onSubmit={searchCenters}>
        <label>Center name<input name="search" type="search" maxLength={120} defaultValue={filters.get('search') ?? ''} /></label>
        <label>District
          <select name="district" defaultValue={filters.get('district') ?? ''}>
            <option value="">All districts</option>
            {sriLankaDistricts.map((district) => <option key={district} value={district}>{district}</option>)}
          </select>
        </label>
        <label>Town<input name="town" maxLength={100} defaultValue={filters.get('town') ?? ''} /></label>
        <label>Device category
          <select key={categories.length} name="category" defaultValue={filters.get('category') ?? ''}>
            <option value="">All categories</option>
            {categories.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        <label>Collection method
          <select name="method" defaultValue={filters.get('method') ?? ''}>
            <option value="">All methods</option>
            <option value="PICKUP">Pickup</option>
            <option value="DROP_OFF">Drop-off</option>
          </select>
        </label>
        <div className="directory-actions">
          <button className="primary-link" type="submit">Search</button>
          {search && <Link className="text-link" to="/centers">Clear filters</Link>}
        </div>
      </form>

      {view.kind === 'loading' && <p role="status">Loading recycling centers.</p>}
      {view.kind === 'error' && (
        <>
          <p className="form-error" role="alert">{view.message}</p>
          <button className="secondary-button" type="button" onClick={() => setAttempt((value) => value + 1)}>Try again</button>
        </>
      )}
      {results && <>
        {results.items.length === 0 && <p role="status">{results.page > 0 ? 'No recycling centers on this page.'
          : search ? 'No centers match these filters.' : 'The directory has no approved centers yet.'}</p>}
        <div className="center-grid">
          {results.items.map((center) => <CenterCard key={center.id} center={center} directorySearch={search} />)}
        </div>
        {(results.totalPages > 1 || results.page > 0) && (
          <nav className="directory-actions directory-pages" aria-label="Directory pages">
            <button className="secondary-button" type="button" disabled={results.page === 0} onClick={() => changePage(results.page - 1)}>Previous</button>
            <span>Page {results.page + 1}{results.totalPages > results.page ? ` of ${results.totalPages}` : ''}</span>
            <button className="secondary-button" type="button" disabled={results.page + 1 >= results.totalPages} onClick={() => changePage(results.page + 1)}>Next</button>
          </nav>
        )}
      </>}
    </main>
  );
}
