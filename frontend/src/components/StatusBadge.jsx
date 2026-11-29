const labels = {
  PENDING: 'Pending review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SUSPENDED: 'Suspended',
};

export default function StatusBadge({ status }) {
  return <span className="status-badge" data-status={status}>{labels[status] ?? status}</span>;
}
