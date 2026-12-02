import { useEffect, useRef, useState } from 'react';
import { Sparkles } from 'lucide-react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import api, { errorMessage, sendWithCsrf } from '../api.js';
import { dayInSriLanka } from '../components/RequestTimeline.jsx';
import { useAuth } from '../context/AuthContext.jsx';

const conditions = {
  WORKING: 'Working',
  PARTIALLY_WORKING: 'Partially working',
  NOT_WORKING: 'Not working',
  DAMAGED: 'Damaged',
};

const categoryLabels = {
  MOBILE_PHONES: 'Mobile phones',
  LAPTOPS_AND_TABLETS: 'Laptops and tablets',
  DESKTOP_COMPUTERS: 'Desktop computers',
  MONITORS: 'Monitors',
  PRINTERS_AND_SCANNERS: 'Printers and scanners',
  COMPUTER_ACCESSORIES: 'Computer accessories',
  NETWORK_EQUIPMENT: 'Network equipment',
  CHARGERS_AND_CABLES: 'Chargers and cables',
  BATTERIES: 'Batteries',
  OTHER_ELECTRONICS: 'Other electronics',
};

function createSubmissionKey() {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function DeviceFields({ deviceId, number, categories, canRemove, remove }) {
  const { refreshSession } = useAuth();
  const field = (name) => `device-${deviceId}-${name}`;
  const [prompt, setPrompt] = useState('');
  const [helperBusy, setHelperBusy] = useState(false);
  const [helperError, setHelperError] = useState('');
  const [suggestion, setSuggestion] = useState(null);
  const [fillKey, setFillKey] = useState(0);
  const [defaults, setDefaults] = useState({});

  async function suggestDetails() {
    const text = prompt.trim();
    if (!text) {
      setHelperError('Describe your device in a few words first.');
      return;
    }
    if (helperBusy) return;
    setHelperBusy(true);
    setHelperError('');
    try {
      const { data } = await sendWithCsrf('post', '/api/ai/device-helper', { description: text }, {}, { timeout: 30000 });
      const accepted = categories.some((category) => category.value === data.category);
      setDefaults({
        name: data.name ?? '',
        category: accepted ? data.category : '',
        brand: data.brand ?? '',
        model: data.model ?? '',
        condition: data.condition ?? '',
        quantity: data.quantity ?? 1,
        estimatedWeightKg: data.estimatedWeightKg ?? '',
        description: text,
        safetyNotes: data.safetyNotes ?? '',
      });
      setSuggestion({ ...data, accepted });
      setFillKey((value) => value + 1);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else setHelperError(errorMessage(error, 'Could not suggest device details. You can fill the form manually.'));
    } finally {
      setHelperBusy(false);
    }
  }

  return (
    <fieldset className="application-options request-device">
      <legend>Device {number}</legend>
      <div className="device-helper">
        <div className="device-helper-row">
          <label>
            Smart device helper (optional)
            <input type="text" value={prompt} maxLength={300} disabled={helperBusy}
              placeholder="e.g. old HP laptop with a swollen battery, or two cracked Redmi phones"
              onChange={(event) => { setPrompt(event.target.value); setHelperError(''); }}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  event.preventDefault();
                  suggestDetails();
                }
              }} />
          </label>
          <button className="secondary-button" type="button" disabled={helperBusy} onClick={suggestDetails}>
            <Sparkles size={16} aria-hidden="true" />
            {helperBusy ? 'Suggesting…' : 'Suggest details'}
          </button>
        </div>
        {helperError && <p className="form-error" role="alert">{helperError}</p>}
        {suggestion && (
          <>
            <p className="device-helper-tip" role="status">
              <strong>{suggestion.source === 'AI' ? 'AI tip' : 'Helper tip'}:</strong> {suggestion.tip} You can edit any suggested field below.
            </p>
            {suggestion.safetyNotes && (
              <p className="device-helper-warning" role="alert">
                <strong>Safety warning:</strong> {suggestion.safetyNotes}
              </p>
            )}
            {!suggestion.accepted && (
              <p className="device-helper-warning" role="alert">
                Suggested category is <strong>{categoryLabels[suggestion.category] ?? suggestion.category}</strong>, which this center does not accept. Choose another center or pick an accepted category below.
              </p>
            )}
          </>
        )}
      </div>
      <div key={fillKey} className="request-device">
        <div className="form-row">
          <label>Device name<input name={field('name')} maxLength={120} defaultValue={defaults.name ?? ''} required /></label>
          <label>Category<select name={field('category')} defaultValue={defaults.category ?? ''} required>
            <option value="" disabled>Select a category</option>
            {categories.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </select></label>
          <label>Brand (optional)<input name={field('brand')} maxLength={80} defaultValue={defaults.brand ?? ''} /></label>
          <label>Model (optional)<input name={field('model')} maxLength={80} defaultValue={defaults.model ?? ''} /></label>
          <label>Condition<select name={field('condition')} defaultValue={defaults.condition ?? ''} required>
            <option value="" disabled>Select a condition</option>
            {Object.entries(conditions).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select></label>
          <label>Quantity<input name={field('quantity')} type="number" min={1} max={1000} defaultValue={defaults.quantity ?? 1} required /></label>
          <label>Estimated weight in kg (optional)
            <input name={field('estimatedWeightKg')} type="number" min="0.001" max="99999.999" step="0.001" defaultValue={defaults.estimatedWeightKg ?? ''} />
            <span className="form-hint">Total estimated weight for this entry.</span>
          </label>
        </div>
        <label>Description (optional)<textarea name={field('description')} rows={2} maxLength={500} defaultValue={defaults.description ?? ''} /></label>
        <label>Safety notes (optional)<textarea name={field('safetyNotes')} rows={2} maxLength={500} defaultValue={defaults.safetyNotes ?? ''} /></label>
      </div>
      {canRemove && <button className="secondary-button" type="button" onClick={remove}>Remove device {number}</button>}
    </fieldset>
  );
}

function RequestForm({ center }) {
  const { user, refreshSession } = useAuth();
  const navigate = useNavigate();
  const [method, setMethod] = useState(center.dropOffAvailable ? 'DROP_OFF' : 'PICKUP');
  const [deviceIds, setDeviceIds] = useState([1]);
  const nextDeviceId = useRef(2);
  const lastSubmission = useRef(null);
  const submitting = useRef(false);
  const [review, setReview] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  function prepareReview(event) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    const devices = deviceIds.map((id) => {
      const value = (field) => fields.get(`device-${id}-${field}`).trim();
      const weight = value('estimatedWeightKg');
      return {
        name: value('name'), category: value('category'), brand: value('brand'), model: value('model'),
        condition: value('condition'), quantity: Number(value('quantity')),
        estimatedWeightKg: weight ? Number(weight) : null,
        description: value('description'), safetyNotes: value('safetyNotes'),
      };
    });
    const input = { centerId: center.id, collectionMethod: method, preferredDate: fields.get('preferredDate'), devices };
    if (method === 'PICKUP') {
      input.collectionAddress = fields.get('collectionAddress').trim();
      input.contactPhone = fields.get('contactPhone').trim();
      input.notes = fields.get('notes').trim();
    }
    const data = JSON.stringify(input);
    if (lastSubmission.current?.data !== data) lastSubmission.current = { data, key: createSubmissionKey() };
    setError('');
    setReview(input);
  }

  async function submitRequest() {
    if (submitting.current) return;
    submitting.current = true;
    setBusy(true);
    setError('');
    try {
      const { data } = await sendWithCsrf('post', '/api/requests', review, { 'Idempotency-Key': lastSubmission.current.key });
      navigate(`/requests/${encodeURIComponent(data.summary.id)}`, { replace: true, state: { submitted: true } });
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        const fields = Object.values(error.response?.data?.fields ?? {});
        setError(fields.length ? fields.join('. ') : errorMessage(error, 'Could not submit your request. Try again.'));
      }
    } finally {
      submitting.current = false;
      setBusy(false);
    }
  }

  return (
    <>
      <p><strong>{center.name}</strong> · {center.town}, {center.district} <Link to="/centers">Change center</Link></p>
      <p>Back up and remove personal data when you can do so safely. For damaged batteries, contact the center before arranging a handover. <Link to="/recycling-guide">Recycling guide</Link></p>
      {error && <p className="form-error" role="alert">{error}</p>}
      <form className="account-form" hidden={review !== null} onSubmit={prepareReview}>
        <div className="form-row">
          <label>Collection method<select value={method} onChange={(event) => setMethod(event.target.value)}>
            {center.pickupAvailable && <option value="PICKUP">Pickup</option>}
            {center.dropOffAvailable && <option value="DROP_OFF">Drop-off</option>}
          </select></label>
          <label>Preferred date<input type="date" name="preferredDate" min={dayInSriLanka()} required /></label>
        </div>
        {method === 'PICKUP' && (
          <>
            <label>Pickup address<textarea name="collectionAddress" rows={2} maxLength={240} required /></label>
            <label>Contact phone<input type="tel" name="contactPhone" defaultValue={user.phone} maxLength={25} required /></label>
            <label>Pickup instructions (optional)<textarea name="notes" rows={2} maxLength={500} /></label>
          </>
        )}
        {deviceIds.map((id, index) => (
          <DeviceFields key={id} deviceId={id} number={index + 1} categories={center.acceptedCategories}
            canRemove={deviceIds.length > 1} remove={() => setDeviceIds((ids) => ids.filter((value) => value !== id))} />
        ))}
        <div className="directory-actions">
          <button className="secondary-button" type="button" disabled={deviceIds.length >= 20}
            onClick={() => {
              const id = nextDeviceId.current++;
              setDeviceIds((ids) => [...ids, id]);
            }}>Add a device</button>
          <button className="primary-link" type="submit">Review request</button>
        </div>
      </form>
      {review && (
        <section aria-labelledby="review-request-heading">
          <h2 id="review-request-heading">Review request</h2>
          <dl className="application-details">
            <div><dt>Preferred date</dt><dd>{review.preferredDate}</dd></div>
            <div><dt>{method === 'PICKUP' ? 'Pickup address' : 'Drop-off address'}</dt>
              <dd>{review.collectionAddress ?? center.address}</dd></div>
            {review.contactPhone && <div><dt>Contact phone</dt><dd>{review.contactPhone}</dd></div>}
            {review.notes && <div><dt>Pickup instructions</dt><dd>{review.notes}</dd></div>}
          </dl>
          <ul className="request-list">
            {review.devices.map((device, index) => (
              <li key={deviceIds[index]}>
                <strong>{device.name}</strong>
                <p>{center.acceptedCategories.find((category) => category.value === device.category).label} · {conditions[device.condition]} · Quantity {device.quantity}</p>
                {(device.brand || device.model) && <p>{[device.brand, device.model].filter(Boolean).join(' ')}</p>}
                {device.estimatedWeightKg && <p>Estimated weight {device.estimatedWeightKg} kg</p>}
                {device.description && <p>{device.description}</p>}
                {device.safetyNotes && <p><strong>Safety notes</strong> {device.safetyNotes}</p>}
              </li>
            ))}
          </ul>
          <div className="directory-actions">
            <button className="secondary-button" type="button" disabled={busy} onClick={() => { setError(''); setReview(null); }}>Edit request</button>
            <button className="primary-link" type="button" disabled={busy} onClick={submitRequest}>{busy ? 'Submitting request.' : 'Submit request'}</button>
          </div>
        </section>
      )}
    </>
  );
}

export default function CreateRequestPage() {
  const [filters] = useSearchParams();
  const centerId = filters.get('center');
  const [view, setView] = useState({ kind: 'loading' });

  useEffect(() => {
    if (!centerId || centerId === 'my-center') return;
    const controller = new AbortController();
    setView({ kind: 'loading' });
    api.get(`/api/centers/${encodeURIComponent(centerId)}`, { signal: controller.signal })
      .then(({ data }) => setView({ kind: 'ready', center: data }))
      .catch((error) => {
        if (!controller.signal.aborted) setView({ kind: 'error', message: errorMessage(error, 'Could not load this center.') });
      });
    return () => controller.abort();
  }, [centerId]);

  const needsCenter = !centerId || centerId === 'my-center';

  return (
    <section className="account-panel application-panel" aria-labelledby="create-request-heading">
      <h1 id="create-request-heading">New collection request</h1>
      {needsCenter && <p>Choose a center that accepts your devices.</p>}
      {!needsCenter && view.kind === 'loading' && <p role="status">Loading the recycling center.</p>}
      {!needsCenter && view.kind === 'error' && <p className="form-error" role="alert">{view.message}</p>}
      {(needsCenter || view.kind === 'error') && <Link className="primary-link" to="/centers">Choose a recycling center</Link>}
      {!needsCenter && view.kind === 'ready' && <RequestForm key={view.center.id} center={view.center} />}
    </section>
  );
}
