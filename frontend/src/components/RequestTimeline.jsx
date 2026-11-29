const timestampFormat = new Intl.DateTimeFormat('en-LK', {
  dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Colombo',
});

const actions = { SUBMITTED: 'Request submitted', CANCELLED: 'Request cancelled' };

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
