import { useEffect, useState } from 'react';
import api, { errorMessage, sendWithCsrf } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const contactFields = [
  { name: 'contactPerson', label: 'Contact person', maxLength: 100 },
  { name: 'email', label: 'Center email', type: 'email', maxLength: 254 },
  { name: 'phone', label: 'Center phone', type: 'tel', maxLength: 25 },
  { name: 'openingHours', label: 'Opening hours', maxLength: 180 },
];

export default function CenterProfilePage() {
  const { refreshSession } = useAuth();
  const [center, setCenter] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);

  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    api.get('/api/centers/my-center', { signal: controller.signal })
      .then(({ data }) => setCenter(data))
      .catch(async (error) => {
        if (controller.signal.aborted) return;
        if (error.response?.status === 401) await refreshSession();
        else setError(errorMessage(error, 'Could not load the center profile.'));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [attempt, refreshSession]);

  async function updateContact(event) {
    event.preventDefault();
    if (busy) return;
    const input = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError('');
    setSaved(false);
    try {
      const { data } = await sendWithCsrf('put', '/api/centers/my-center', input);
      setCenter(data);
      setSaved(true);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        const fields = Object.values(error.response?.data?.fields ?? {});
        setError(fields.length ? fields.join('. ') : errorMessage(error, 'Could not update the contact details.'));
        if (error.response?.status === 409) setAttempt((value) => value + 1);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="account-panel application-panel">
      <h1>Center profile</h1>
      {loading && <p role="status">Loading center profile.</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {center && <>
        <div className="application-heading"><h2>{center.name}</h2><StatusBadge status={center.verificationStatus} /></div>
        <p>{center.address} · {center.town}, {center.district}</p>
        {!center.active && <p>Contact details are read-only while the center is suspended.</p>}
        {saved && <p role="status" className="form-success">Center contact details saved.</p>}
        <form key={`${center.contactPerson}|${center.email}|${center.phone}|${center.openingHours}|${center.active}`}
          className="account-form" onSubmit={updateContact} onChange={() => setSaved(false)}>
          {contactFields.map(({ name, label, type, maxLength }) => (
            <label key={name}>{label}
              <input name={name} type={type ?? 'text'} maxLength={maxLength}
                defaultValue={center[name]} readOnly={!center.active} required />
            </label>
          ))}
          {center.active && <button className="primary-link" type="submit" disabled={busy}>
            {busy ? 'Saving contact details.' : 'Save contact details'}
          </button>}
        </form>
      </>}
    </section>
  );
}
