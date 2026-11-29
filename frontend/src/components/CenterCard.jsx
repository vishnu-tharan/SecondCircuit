import { ArrowRight, MapPin } from 'lucide-react';
import { Link } from 'react-router-dom';
import StatusBadge from './StatusBadge.jsx';

export default function CenterCard({ center, directorySearch }) {
  const methods = [center.pickupAvailable && 'Pickup', center.dropOffAvailable && 'Drop-off'].filter(Boolean);

  return (
    <article className="center-card">
      <div className="center-card-heading">
        <h2>{center.name}</h2>
        <StatusBadge status={center.verificationStatus} label="SecondCircuit approved" />
      </div>
      <p className="center-location"><MapPin size={18} aria-hidden="true" /> {center.town}, {center.district}</p>
      <p>{center.address}</p>
      <p><strong>Devices</strong> {center.acceptedCategories.map((category) => category.label).join(', ')}</p>
      <p><strong>Collection</strong> {methods.join(' and ')}</p>
      <Link className="text-link" to={`/centers/${encodeURIComponent(center.id)}`} state={{ directorySearch }}
        aria-label={`View details for ${center.name}`}>
        View details <ArrowRight size={17} aria-hidden="true" />
      </Link>
    </article>
  );
}
