import { requestStatusLabels } from './StatusBadge.jsx';

const collectionZone = 'Asia/Colombo';
const timestampFormat = new Intl.DateTimeFormat('en-LK', { dateStyle: 'medium', timeStyle: 'short', timeZone: collectionZone });
const dayFormat = new Intl.DateTimeFormat('en', {
  timeZone: collectionZone, year: 'numeric', month: '2-digit', day: '2-digit',
});

const actions = {
  SUBMITTED: 'Request submitted',
  ACCEPTED: 'Request accepted',
  REJECTED: 'Request rejected',
  SCHEDULED: 'Collection scheduled',
  RECEIVED: 'Devices received',
  PROCESSING_STARTED: 'Processing started',
  OUTCOMES_RECORDED: 'Processing outcomes recorded',
  COMPLETED: 'Request completed',
  CANCELLED: 'Request cancelled',
};

export function dayInSriLanka(date = new Date()) {
  const parts = dayFormat.formatToParts(date);
  return ['year', 'month', 'day'].map((part) => parts.find((item) => item.type === part).value).join('-');
}

export function formatRequestTimestamp(timestamp) {
  return timestampFormat.format(new Date(timestamp));
}

export function requestActionLabel(action) {
  return actions[action] ?? action;
}

export default function RequestTimeline({ events = [] }) {
  return (
    <section aria-labelledby="request-timeline-heading">
      <h2 id="request-timeline-heading">Request history</h2>
      {events.length === 0 && <p>No activity has been recorded.</p>}
      <ol className="request-timeline">
        {events.map((event, index) => (
          <li key={`${event.timestamp}-${index}`}>
            <strong>{requestActionLabel(event.action)}</strong>
            {event.previousStatus && event.previousStatus !== event.newStatus && (
              <p>From {requestStatusLabels[event.previousStatus]} to {requestStatusLabels[event.newStatus]}</p>
            )}
            <p><time dateTime={event.timestamp}>{formatRequestTimestamp(event.timestamp)}</time> · {event.performedByName}</p>
            {event.notes && <p>{event.notes}</p>}
          </li>
        ))}
      </ol>
    </section>
  );
}
