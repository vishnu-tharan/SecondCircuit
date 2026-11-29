import { ImpactSummary, useDashboard } from './DashboardPage.jsx';

export default function ContributionPage() {
  const view = useDashboard(true);
  const impact = view.data?.impact;
  const outcomes = impact ? [
    ['Repaired', impact.devicesRepaired], ['Reused', impact.devicesReused],
    ['Recycled', impact.devicesRecycled], ['Transferred for treatment', impact.devicesTransferred],
  ] : [];
  const processed = outcomes.reduce((sum, [, quantity]) => sum + quantity, 0);

  return (
    <section className="account-panel statistics-panel" aria-labelledby="contribution-heading">
      <h1 id="contribution-heading">My contribution</h1>
      {view.kind === 'loading' && <p role="status">Loading your contribution.</p>}
      {view.kind === 'error' && <><p className="form-error" role="alert">{view.message}</p>
        <button type="button" className="secondary-button" onClick={view.retry}>Try again</button></>}
      {impact && <>
        <p>Completed requests <strong>{impact.completedRequests}</strong></p>
        <ImpactSummary impact={impact} headingId="contribution-totals" receivedLabel="Devices handed over" />
        {processed > 0 && <section className="statistics-section" aria-labelledby="contribution-outcomes">
          <h2 id="contribution-outcomes">Outcomes from completed requests</h2>
          <ul className="outcome-breakdown">{outcomes.map(([label, quantity]) => (
            <li key={label}>
              <div><strong>{label}</strong><span>{quantity}</span></div>
              <meter min={0} max={processed} value={quantity} aria-label={`${label} devices`} />
            </li>
          ))}</ul>
        </section>}
      </>}
    </section>
  );
}
