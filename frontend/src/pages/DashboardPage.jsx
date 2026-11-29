import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import { formatRequestTimestamp, requestActionLabel } from '../components/RequestTimeline.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const roleTitles = {
  USER: 'Your dashboard',
  CENTER_STAFF: 'Recycling center dashboard',
  ADMIN: 'Administrator dashboard',
};

const numberFormat = new Intl.NumberFormat('en-LK', { maximumFractionDigits: 3 });

export function formatWeight(value) {
  return `${numberFormat.format(value)} kg`;
}

export function StatisticsGrid({ items }) {
  return <dl className="statistics-grid">
    {items.map(([label, value]) => (
      <div className="statistic" key={label}><dt>{label}</dt><dd>{typeof value === 'number' ? numberFormat.format(value) : value}</dd></div>
    ))}
  </dl>;
}

export function ImpactSummary({ impact, headingId, receivedLabel = 'Devices received' }) {
  return (
    <section aria-labelledby={headingId} className="statistics-section">
      <h2 id={headingId}>Environmental contribution</h2>
      <StatisticsGrid items={[
        [receivedLabel, impact.devicesReceived], ['Measured weight received', formatWeight(impact.receivedWeightKg)],
        ['Devices repaired', impact.devicesRepaired], ['Devices reused', impact.devicesReused],
        ['Devices recycled', impact.devicesRecycled], ['Transferred for treatment', impact.devicesTransferred],
        ['Confirmed recycled weight', formatWeight(impact.confirmedRecycledWeightKg)],
      ]} />
    </section>
  );
}

export function useDashboard(personal = false) {
  const { user, refreshSession } = useAuth();
  const [view, setView] = useState({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get('/api/dashboard', { params: personal ? { personal: true } : undefined, signal: controller.signal })
      .then(({ data }) => {
        if (!personal && user && data.role !== user.role) {
          refreshSession();
          return;
        }
        setView({ kind: 'ready', data });
      })
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setView({ kind: 'error', message: errorMessage(error, 'Could not load statistics.') });
      });
    return () => controller.abort();
  }, [attempt, personal, user?.role, refreshSession]);

  return { ...view, retry: () => setAttempt((value) => value + 1) };
}

function requestStatistics(data) {
  const { counts, role } = data;
  if (role === 'CENTER_STAFF') return [
    ['Incoming requests', counts.pending], ['Accepted requests', counts.accepted],
    ['Scheduled collections', counts.scheduled], ['Received requests', counts.received],
    ['Requests in processing', counts.processing], ['Completed requests', counts.completed],
  ];
  return [['Submitted requests', counts.total], ['Active requests', counts.active], ['Completed requests', counts.completed]];
}

function RecentActivity({ data }) {
  return (
    <section className="statistics-section" aria-labelledby="dashboard-activity">
      <h2 id="dashboard-activity">Recent activity</h2>
      {data.recentActivity.length === 0 && <p>No request activity yet.</p>}
      <ul className="request-list">
        {data.recentActivity.map((event, index) => (
          <li key={`${event.requestId}-${event.timestamp}-${index}`}>
            <div className="application-heading">
              <Link className="text-link" to={`${data.role === 'ADMIN' ? '/admin/requests' : '/requests'}/${encodeURIComponent(event.requestId)}`}>{event.requestNumber}</Link>
              <StatusBadge status={event.status} label={event.status === 'PENDING' ? 'Pending' : undefined} />
            </div>
            <p>{requestActionLabel(event.action)} · {event.centerName}</p>
            <p><time dateTime={event.timestamp}>{formatRequestTimestamp(event.timestamp)}</time></p>
          </li>
        ))}
      </ul>
    </section>
  );
}

export default function DashboardPage() {
  const { user } = useAuth();
  const view = useDashboard();
  const data = view.data;
  const role = data?.role ?? user.role;

  return (
    <section className="account-panel statistics-panel" aria-labelledby="dashboard-heading">
      <h1 id="dashboard-heading">{roleTitles[role]}</h1>
      <p>Welcome, {user.name}.</p>
      {data?.centerName && <p>{data.centerName}</p>}
      <div className="directory-actions">
        {role === 'USER' && <><Link className="primary-link" to="/requests/new">New request</Link><Link className="text-link" to="/centers">Find recycling centers</Link></>}
        {role === 'CENTER_STAFF' && <Link className="primary-link" to="/center-requests">View center requests</Link>}
        {role === 'ADMIN' && <><Link className="primary-link" to="/admin/requests">Browse collection requests</Link>
          <Link className="text-link" to="/admin/centers">Review centers</Link></>}
        <Link className="text-link" to="/profile">View your profile</Link>
      </div>
      {view.kind === 'loading' && <p role="status">Loading dashboard statistics.</p>}
      {view.kind === 'error' && <><p className="form-error" role="alert">{view.message}</p>
        <button type="button" className="secondary-button" onClick={view.retry}>Try again</button></>}
      {data && <>
        {data.admin && <section className="statistics-section" aria-labelledby="dashboard-platform">
          <h2 id="dashboard-platform">Accounts and recycling centers</h2>
          <StatisticsGrid items={[
            ['Registered users', data.admin.totalUsers], ['Active accounts', data.admin.activeUsers],
            ['Pending center applications', data.admin.pendingApplications],
            ['Approved active centers', data.admin.approvedActiveCenters], ['Suspended centers', data.admin.suspendedCenters],
          ]} />
        </section>}
        <section className="statistics-section" aria-labelledby="dashboard-requests">
          <h2 id="dashboard-requests">Collection requests</h2>
          <StatisticsGrid items={requestStatistics(data)} />
        </section>
        <ImpactSummary impact={data.impact} headingId="dashboard-impact" receivedLabel={role === 'USER' ? 'Devices handed over' : undefined} />
        {role === 'USER' && <section className="statistics-section" aria-labelledby="dashboard-active">
          <h2 id="dashboard-active">Active requests</h2>
          {data.activeRequests.length === 0 && <p>No active requests.</p>}
          <ul className="request-list">{data.activeRequests.map((request) => (
            <li key={request.id}>
              <div className="application-heading">
                <Link className="text-link" to={`/requests/${encodeURIComponent(request.id)}`}>{request.requestNumber}</Link>
                <StatusBadge status={request.status} label={request.status === 'PENDING' ? 'Pending' : undefined} />
              </div>
              <p>{request.centerName}</p>
            </li>
          ))}</ul>
        </section>}
        <RecentActivity data={data} />
      </>}
    </section>
  );
}
