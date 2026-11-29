import { useEffect, useState } from 'react';
import { ArrowLeft } from 'lucide-react';
import { Link, useLocation, useParams } from 'react-router-dom';
import api, { errorMessage } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const serviceNames = {
  REPAIR: 'Repair',
  REUSE: 'Reuse',
  RECYCLING: 'Recycling',
  TRANSFER_FOR_TREATMENT: 'Transfer for specialized treatment',
};

export default function CenterDetailsPage() {
  const { user } = useAuth();
  const { id } = useParams();
  const { state } = useLocation();
  const [view, setView] = useState({ kind: 'loading' });

  useEffect(() => {
    if (id === 'my-center') {
      setView({ kind: 'error', message: 'This recycling center is unavailable in the public directory.' });
      return;
    }
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get(`/api/centers/${encodeURIComponent(id)}`, { signal: controller.signal })
      .then(({ data }) => setView({ kind: 'ready', center: data }))
      .catch((error) => {
        if (!controller.signal.aborted) {
          setView({ kind: 'error', message: errorMessage(error, 'Could not load this center. Try again later.') });
        }
      });
    return () => controller.abort();
  }, [id]);

  const center = view.center;

  return (
    <main className="page-width information-page">
      <Link className="text-link directory-back" to={{ pathname: '/centers', search: state?.directorySearch ?? '' }}>
        <ArrowLeft size={17} aria-hidden="true" /> Back to recycling centers
      </Link>
      {view.kind === 'loading' && <p role="status">Loading center details.</p>}
      {view.kind === 'error' && <p className="form-error" role="alert">{view.message}</p>}
      {center && (
        <>
          <header className="information-intro">
            <div className="center-card-heading">
              <h1>{center.name}</h1>
              <StatusBadge status={center.verificationStatus} label="SecondCircuit approved" />
            </div>
            <p>{center.town}, {center.district}</p>
            <p>{center.description}</p>
          </header>
          <section className="information-section" aria-labelledby="center-contact">
            <h2 id="center-contact">Contact and opening hours</h2>
            <dl className="application-details">
              <div><dt>Address</dt><dd>{center.address}</dd></div>
              <div><dt>Opening hours</dt><dd>{center.openingHours}</dd></div>
              <div><dt>Phone</dt><dd><a href={`tel:${center.phone.replace(/[^0-9+]/g, '')}`}>{center.phone}</a></dd></div>
              <div><dt>Email</dt><dd><a href={`mailto:${encodeURIComponent(center.email).replace('%40', '@')}`}>{center.email}</a></dd></div>
            </dl>
          </section>
          <section className="information-section" aria-labelledby="center-services">
            <h2 id="center-services">Services and collection</h2>
            <p>{center.services.map((service) => serviceNames[service]).join(', ')}</p>
            <ul>
              {center.pickupAvailable && <li>Pickup available</li>}
              {center.dropOffAvailable && <li>Drop-off available</li>}
            </ul>
          </section>
          <section className="information-section" aria-labelledby="center-devices">
            <h2 id="center-devices">Accepted devices</h2>
            <ul className="device-list">
              {center.acceptedCategories.map(({ value, label }) => <li key={value}>{label}</li>)}
            </ul>
          </section>
          {(!user || user.role === 'USER') && (
            <Link className="primary-link" to={`/requests/new?${new URLSearchParams({ center: center.id })}`}>
              Start a collection request
            </Link>
          )}
        </>
      )}
    </main>
  );
}
