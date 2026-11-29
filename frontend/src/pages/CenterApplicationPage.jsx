import { useEffect, useState } from 'react';
import api, { errorMessage, sendWithCsrf } from '../api.js';
import StatusBadge from '../components/StatusBadge.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { sriLankaDistricts } from '../districts.js';

const centerFields = [
  { name: 'name', label: 'Center name', maxLength: 120 },
  { name: 'contactPerson', label: 'Contact person', maxLength: 100 },
  { name: 'email', label: 'Center email', type: 'email', maxLength: 254 },
  { name: 'phone', label: 'Center phone', type: 'tel', maxLength: 25 },
  { name: 'district', label: 'District', maxLength: 80 },
  { name: 'town', label: 'Town', maxLength: 100 },
  { name: 'address', label: 'Center address', maxLength: 240 },
  { name: 'openingHours', label: 'Opening hours', maxLength: 180, placeholder: 'Monday to Friday, 9 am to 5 pm' },
];

const services = [
  { value: 'REPAIR', label: 'Repair' },
  { value: 'REUSE', label: 'Reuse' },
  { value: 'RECYCLING', label: 'Recycling' },
  { value: 'TRANSFER_FOR_TREATMENT', label: 'Transfer for specialized treatment' },
];

const handoverMethods = [
  { value: 'pickupAvailable', label: 'Pickup' },
  { value: 'dropOffAvailable', label: 'Drop-off' },
];

const dateFormat = new Intl.DateTimeFormat('en-LK', { dateStyle: 'medium' });

function CheckboxGroup({ legend, name, options, error }) {
  return (
    <fieldset className="application-options" aria-describedby={error ? `${name ?? 'handover'}-error` : undefined}>
      <legend>{legend}</legend>
      <div className="checkbox-grid">
        {options.map(({ value, label }) => (
          <label className="check-option" key={value}>
            <input type="checkbox" name={name ?? value} value={value} />
            <span>{label}</span>
          </label>
        ))}
      </div>
      {error && <p className="field-error" id={`${name ?? 'handover'}-error`}>{error}</p>}
    </fieldset>
  );
}

function ApplicationStatus({ application }) {
  return (
    <>
      <div className="application-heading">
        <h2>{application.name}</h2>
        <StatusBadge status={application.verificationStatus} />
      </div>
      <dl className="application-details">
        <div><dt>Location</dt><dd>{application.town}, {application.district}</dd></div>
        <div><dt>Submitted</dt><dd>{dateFormat.format(new Date(application.submittedAt))}</dd></div>
      </dl>
      {application.verificationStatus === 'PENDING' && <p>Your application has been received and is waiting for review.</p>}
      {application.verificationNotes && <p>Review reason: {application.verificationNotes}</p>}
    </>
  );
}

export default function CenterApplicationPage() {
  const { user, refreshSession } = useAuth();
  const [view, setView] = useState({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;

    async function loadApplication() {
      try {
        const response = await api.get('/api/centers/my-center', {
          signal,
          validateStatus: (status) => status === 200 || status === 404,
        });
        if (response.status === 200) {
          if (!signal.aborted) setView({ kind: 'submitted', application: response.data });
        } else if (user.role === 'USER') {
          const { data: categories } = await api.get('/api/categories', { signal });
          if (!signal.aborted) setView({ kind: 'form', categories });
        } else if (!signal.aborted) {
          setView({ kind: 'error', message: 'No recycling center application was found for your account.' });
        }
      } catch (error) {
        if (signal.aborted) return;
        if (error.response?.status === 401) {
          await refreshSession();
          return;
        }
        setView({ kind: 'error', message: errorMessage(error, 'Could not load your application. Try again.') });
      }
    }

    loadApplication();
    return () => controller.abort();
  }, [attempt, user.role, refreshSession]);

  function reload() {
    setView({ kind: 'loading' });
    setAttempt((value) => value + 1);
  }

  async function openResubmitForm() {
    setView({ kind: 'loading' });
    setError('');
    setFieldErrors({});
    try {
      const { data: categories } = await api.get('/api/categories');
      setView({ kind: 'form', categories });
    } catch (error) {
      setView({ kind: 'error', message: errorMessage(error, 'Could not load device categories. Try again.') });
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (busy) return;
    const fields = new FormData(event.currentTarget);
    const input = {
      ...Object.fromEntries(fields),
      acceptedCategories: fields.getAll('acceptedCategories'),
      services: fields.getAll('services'),
      pickupAvailable: fields.has('pickupAvailable'),
      dropOffAvailable: fields.has('dropOffAvailable'),
    };
    const missing = {};
    if (input.acceptedCategories.length === 0) missing.acceptedCategories = 'Select at least one device category.';
    if (input.services.length === 0) missing.services = 'Select at least one service.';
    if (!input.pickupAvailable && !input.dropOffAvailable) missing.handover = 'Select pickup, drop-off, or both.';
    setFieldErrors(missing);
    setError('');
    if (Object.keys(missing).length > 0) {
      setError('Check the highlighted fields.');
      return;
    }

    setBusy(true);
    try {
      const { data } = await sendWithCsrf('post', '/api/centers/apply', input);
      setView({ kind: 'submitted', application: data });
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else if (error.response?.status === 409) reload();
      else {
        setError(errorMessage(error, 'Could not submit your application. Try again.'));
        setFieldErrors(error.response?.data?.fields ?? {});
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="account-panel application-panel" aria-labelledby="center-application-heading">
      <h1 id="center-application-heading">Recycling center application</h1>
      {view.kind === 'loading' && <p role="status">Checking your application.</p>}
      {view.kind === 'error' && (
        <>
          <p className="form-error" role="alert">{view.message}</p>
          <button className="secondary-button" type="button" onClick={reload}>Try again</button>
        </>
      )}
      {view.kind === 'submitted' && <>
        <ApplicationStatus application={view.application} />
        <div className="directory-actions">
          <button className="secondary-button" type="button" onClick={refreshSession}>Refresh status</button>
          {view.application.verificationStatus === 'REJECTED' && user.role === 'USER' && (
            <button className="primary-link" type="button" onClick={openResubmitForm}>Apply again</button>
          )}
        </div>
      </>}
      {view.kind === 'form' && (
        <>
          <p>Enter your center’s contact details and the services it provides.</p>
          {error && <p className="form-error" role="alert">{error}</p>}
          <form className="account-form" onSubmit={handleSubmit}>
            <div className="form-row">
              {centerFields.map(({ name, label, type, maxLength, placeholder }) => (
                <label key={name}>
                  {label}
                  {name === 'district' ? (
                    <select name={name} defaultValue="" aria-invalid={Boolean(fieldErrors[name])} required>
                      <option value="" disabled>Select a district</option>
                      {sriLankaDistricts.map((district) => <option key={district} value={district}>{district}</option>)}
                    </select>
                  ) : (
                    <input name={name} type={type ?? 'text'} maxLength={maxLength} placeholder={placeholder}
                      aria-invalid={Boolean(fieldErrors[name])} required />
                  )}
                  {fieldErrors[name] && <span className="field-error">{fieldErrors[name]}</span>}
                </label>
              ))}
            </div>
            <label>
              Center description
              <textarea name="description" rows={3} maxLength={1000} aria-invalid={Boolean(fieldErrors.description)} required />
              {fieldErrors.description && <span className="field-error">{fieldErrors.description}</span>}
            </label>
            <CheckboxGroup legend="Accepted devices" name="acceptedCategories" options={view.categories} error={fieldErrors.acceptedCategories} />
            <CheckboxGroup legend="Services" name="services" options={services} error={fieldErrors.services} />
            <CheckboxGroup legend="Collection methods" options={handoverMethods} error={fieldErrors.handover} />
            <label>
              Registration or authorization reference (optional)
              <input name="registrationReference" maxLength={160} aria-invalid={Boolean(fieldErrors.registrationReference)} />
              {fieldErrors.registrationReference && <span className="field-error">{fieldErrors.registrationReference}</span>}
            </label>
            <button className="primary-link" type="submit" disabled={busy}>
              {busy ? 'Submitting application.' : 'Submit application'}
            </button>
          </form>
        </>
      )}
    </section>
  );
}
