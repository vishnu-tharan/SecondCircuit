const labels = {
  PENDING: 'Pending review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SUSPENDED: 'Suspended',
  APPROVAL_INCOMPLETE: 'Approval incomplete',
  ACTIVE: 'Active',
  INACTIVE: 'Inactive',
};

export default function StatusBadge({ status, label }) {
  return <span className="status-badge" data-status={status}>{label ?? labels[status] ?? status}</span>;
}
