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
  CANCELLED: 'Request cancelled',
};

export function todayInSriLanka() {
  const parts = dayFormat.formatToParts(new Date());
  return ['year', 'month', 'day'].map((part) => parts.find((item) => item.type === part).value).join('-');
}

export default function RequestTimeline({ events }) {
  return (
    <section aria-labelledby="request-timeline-heading">
      <h2 id="request-timeline-heading">Activity</h2>
      <ol className="request-timeline">
        {events.map((event, index) => (
          <li key={`${event.timestamp}-${index}`}>
            <strong>{actions[event.action] ?? event.action}</strong>
            <p><time dateTime={event.timestamp}>{timestampFormat.format(new Date(event.timestamp))}</time> · {event.performedByName}</p>
            {event.notes && <p>{event.notes}</p>}
          </li>
        ))}
      </ol>
    </section>
  );
}
