import { useEffect, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import RequestActions, { outcomeLabels } from '../components/RequestActions.jsx';
import RequestTimeline, { formatRequestTimestamp } from '../components/RequestTimeline.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

function formatLabel(code) {
  const label = code.toLowerCase().replaceAll('_', ' ');
  return label.charAt(0).toUpperCase() + label.slice(1);
}

export default function RequestDetailsPage({ admin = false }) {
  const { id } = useParams();
  const { state } = useLocation();
  const { refreshSession } = useAuth();
  const [view, setView] = useState({ kind: 'loading' });

  useEffect(() => {
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get(`/api/requests/${encodeURIComponent(id)}`, { signal: controller.signal })
      .then(({ data }) => setView({ kind: 'ready', request: data }))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setView({ kind: 'error', message: errorMessage(error, 'Could not load this request.') });
      });
    return () => controller.abort();
  }, [id, refreshSession]);

  const request = view.request;
  const summary = request?.summary;
  const centerList = state?.requestList?.pathname === '/center-requests' || request?.assignedToCenter;
  const defaultBack = admin ? '/admin/requests' : centerList ? '/center-requests' : '/requests';
  const back = state?.requestList ?? { pathname: defaultBack, search: centerList ? '?status=ALL' : '' };

  return (
    <section className="account-panel application-panel" aria-labelledby="request-details-heading">
      <Link className="text-link directory-back" to={back}>
        {admin ? 'Back to all requests' : centerList ? 'Back to center requests' : 'Back to my requests'}
      </Link>
      <div className="request-heading">
        <h1 id="request-details-heading">{summary?.requestNumber ?? 'Collection request'}</h1>
        {summary && <StatusBadge status={summary.status} label={summary.status === 'PENDING' ? 'Pending' : undefined} />}
      </div>
      {view.kind === 'loading' && <p role="status">Loading the request.</p>}
      {view.kind === 'error' && <p className="form-error" role="alert">{view.message}</p>}
      {request && (
        <>
          {state?.submitted && summary.status === 'PENDING' && <p className="form-success" role="status">Collection request submitted.</p>}
          <dl className="application-details">
            <div><dt>Submitted</dt><dd><time dateTime={summary.createdAt}>{formatRequestTimestamp(summary.createdAt)}</time></dd></div>
            <div><dt>Recycling center</dt><dd>{summary.centerName}</dd></div>
            <div><dt>Method</dt><dd>{summary.collectionMethod === 'PICKUP' ? 'Pickup' : 'Drop-off'}</dd></div>
            <div><dt>Preferred date</dt><dd><time dateTime={summary.preferredDate}>{summary.preferredDate}</time></dd></div>
            {summary.scheduledDate && <div><dt>Scheduled date</dt><dd><time dateTime={summary.scheduledDate}>{summary.scheduledDate}</time></dd></div>}
            {request.receivedAt && <div><dt>Received</dt><dd><time dateTime={request.receivedAt}>{formatRequestTimestamp(request.receivedAt)}</time></dd></div>}
            {request.completedAt && <div><dt>Completed</dt><dd><time dateTime={request.completedAt}>{formatRequestTimestamp(request.completedAt)}</time></dd></div>}
            {request.collectionAddress && <div><dt>Pickup address</dt><dd>{request.collectionAddress}</dd></div>}
            {request.contactPhone && <div><dt>Contact phone</dt><dd>{request.contactPhone}</dd></div>}
            {request.notes && <div><dt>Pickup instructions</dt><dd>{request.notes}</dd></div>}
            {request.collectionInstructions && <div><dt>Center instructions</dt><dd>{request.collectionInstructions}</dd></div>}
            {request.rejectionReason && <div><dt>Rejection reason</dt><dd>{request.rejectionReason}</dd></div>}
            {request.cancellationReason && <div><dt>Cancellation reason</dt><dd>{request.cancellationReason}</dd></div>}
          </dl>
          {!admin && !request.assignedToCenter && summary.status === 'SCHEDULED' && (
            <p>Contact the center to coordinate a cancellation.
              {request.centerPhone && <> <a href={`tel:${request.centerPhone.replace(/[^0-9+]/g, '')}`}>{request.centerPhone}</a></>}
            </p>
          )}
          <h2>Devices</h2>
          <ul className="request-list">
            {request.devices.map((device) => (
              <li key={device.deviceId}>
                <strong>{device.name}</strong>
                <p>{formatLabel(device.category)} · {formatLabel(device.condition)} · Requested quantity {device.requestedQuantity}</p>
                {(device.brand || device.model) && <p>{[device.brand, device.model].filter(Boolean).join(' ')}</p>}
                {device.estimatedWeightKg && <p>Estimated weight {device.estimatedWeightKg} kg</p>}
                {device.description && <p>{device.description}</p>}
                {device.safetyNotes && <p><strong>Safety notes</strong> {device.safetyNotes}</p>}
                {device.receivedQuantity != null && (
                  <>
                    <p><strong>Received quantity</strong> {device.receivedQuantity} · <strong>Measured weight</strong> {device.measuredWeightKg} kg</p>
                    {device.discrepancyNotes && <p><strong>Quantity difference</strong> {device.discrepancyNotes}</p>}
                  </>
                )}
                {device.processingOutcomes?.length > 0 && (
                  <ul className="request-outcomes" aria-label={`${device.name} outcomes`}>
                    {device.processingOutcomes.map((outcome, index) => (
                      <li key={`${outcome.outcomeType}-${outcome.processedAt}-${index}`}>
                        <strong>{outcomeLabels[outcome.outcomeType]}</strong> · Quantity {outcome.quantity} · {outcome.weightKg} kg
                        {' · '}<time dateTime={outcome.processedAt}>{outcome.processedAt}</time>
                        {outcome.notes && <p>{outcome.notes}</p>}
                      </li>
                    ))}
                  </ul>
                )}
              </li>
            ))}
          </ul>
          <RequestTimeline events={request.activityHistory} />
          {!admin && <RequestActions key={summary.id} request={request} onUpdate={(updated) => setView({ kind: 'ready', request: updated })} />}
        </>
      )}
    </section>
  );
}
