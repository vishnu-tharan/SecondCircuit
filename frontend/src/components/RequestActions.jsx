import { useRef, useState } from 'react';
import { errorMessage, sendWithCsrf } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { dayInSriLanka } from './RequestTimeline.jsx';

export const outcomeLabels = {
  REUSED: 'Reused',
  REPAIRED: 'Repaired',
  RECYCLED: 'Recycled',
  TRANSFERRED_FOR_TREATMENT: 'Transferred for treatment',
};

function ReceiptForm({ devices, busy, onSave }) {
  function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    onSave({ devices: devices.map((device) => ({
      deviceId: device.deviceId,
      quantity: Number(form.get(`quantity-${device.deviceId}`)),
      weightKg: Number(form.get(`weight-${device.deviceId}`)),
      discrepancyNotes: form.get(`discrepancy-${device.deviceId}`),
    })) });
  }

  return (
    <form className="account-form" onSubmit={submit}>
      <h2>Record device receipt</h2>
      {devices.map((device) => (
        <fieldset className="application-options request-device" key={device.deviceId} disabled={busy}>
          <legend>{device.name}</legend>
          <p>Requested quantity {device.requestedQuantity}</p>
          <div className="form-row">
            <label>Received quantity<input name={`quantity-${device.deviceId}`} type="number" min={0} max={1000}
              defaultValue={device.requestedQuantity} required /></label>
            <label>Measured weight in kg<input name={`weight-${device.deviceId}`} type="number" min={0} max="99999.999"
              step="0.001" required /></label>
          </div>
          <label>Reason for a quantity difference<textarea name={`discrepancy-${device.deviceId}`} rows={2} maxLength={500} /></label>
        </fieldset>
      ))}
      <button className="primary-link" type="submit" disabled={busy}>Confirm receipt</button>
    </form>
  );
}

function OutcomesForm({ request, busy, onEdit, onSave }) {
  const devices = request.devices.filter((device) => device.receivedQuantity > 0);
  const [rows, setRows] = useState(() => Object.fromEntries(devices.map((device) => [device.deviceId,
    device.processingOutcomes.map((outcome, index) => ({ key: index, ...outcome }))])));
  const nextRow = useRef(20);
  const today = dayInSriLanka();
  const receiptDay = dayInSriLanka(new Date(request.receivedAt));

  function addOutcome(deviceId) {
    const key = nextRow.current++;
    setRows((current) => ({ ...current, [deviceId]: [...current[deviceId], { key }] }));
    onEdit();
  }

  function removeOutcome(deviceId, key) {
    setRows((current) => ({ ...current, [deviceId]: current[deviceId].filter((row) => row.key !== key) }));
    onEdit();
  }

  function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const updated = devices.map(({ deviceId }) => ({ deviceId, outcomes: rows[deviceId].map(({ key }) => {
      const value = (name) => form.get(`${deviceId}-${key}-${name}`);
      return {
        outcomeType: value('type'), quantity: Number(value('quantity')), weightKg: Number(value('weight')),
        processedAt: value('date'), notes: value('notes'),
      };
    }) }));
    onSave({ version: request.version, devices: updated });
  }

  return (
    <form className="account-form" onSubmit={submit} onChange={onEdit}>
      <h2>Record processing outcomes</h2>
      {devices.map((device) => (
        <fieldset className="application-options request-device" key={device.deviceId} disabled={busy}>
          <legend>{device.name}</legend>
          <p>Received quantity {device.receivedQuantity} · Measured weight {device.measuredWeightKg} kg</p>
          {rows[device.deviceId].map((row, index) => {
            const field = (name) => `${device.deviceId}-${row.key}-${name}`;
            return (
              <fieldset className="application-options request-device" key={row.key}>
                <legend>Outcome {index + 1}</legend>
                <div className="form-row">
                  <label>Outcome<select name={field('type')} defaultValue={row.outcomeType ?? ''} required>
                    <option value="" disabled>Select an outcome</option>
                    {Object.entries(outcomeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                  </select></label>
                  <label>Quantity<input name={field('quantity')} type="number" min={1} max={device.receivedQuantity}
                    defaultValue={row.quantity ?? 1} required /></label>
                  <label>Outcome weight in kg<input name={field('weight')} type="number" min={0} max={device.measuredWeightKg}
                    step="0.001" defaultValue={row.weightKg} required /></label>
                  <label>Processing date<input name={field('date')} type="date" min={receiptDay} max={today}
                    defaultValue={row.processedAt ?? today} required /></label>
                </div>
                <label>Notes (optional)<textarea name={field('notes')} rows={2} maxLength={500} defaultValue={row.notes ?? ''} /></label>
                <button className="secondary-button" type="button" disabled={busy}
                  onClick={() => removeOutcome(device.deviceId, row.key)}>Remove outcome {index + 1}</button>
              </fieldset>
            );
          })}
          <button className="secondary-button" type="button" disabled={busy || rows[device.deviceId].length >= 20}
            onClick={() => addOutcome(device.deviceId)}>Add outcome</button>
        </fieldset>
      ))}
      <button className="primary-link" type="submit" disabled={busy}>Save outcomes</button>
    </form>
  );
}

export default function RequestActions({ request, onUpdate }) {
  const { refreshSession } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [outcomesDirty, setOutcomesDirty] = useState(false);
  const actions = request.staffActions ?? [];
  const coordinatedCancellation = actions.includes('CANCEL');

  if (!request.canCancel && actions.length === 0 && !error) return null;

  async function updateRequest(action, input, method = 'patch') {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      const { data } = await sendWithCsrf(method, `/api/requests/${encodeURIComponent(request.summary.id)}/${action}`, input);
      if (action === 'outcomes') setOutcomesDirty(false);
      onUpdate(data);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        const fields = Object.values(error.response?.data?.fields ?? {});
        setError(fields.length ? fields.join('. ') : errorMessage(error, 'Could not update this request.'));
      }
    } finally {
      setBusy(false);
    }
  }

  function submitForm(event, action, confirmation) {
    event.preventDefault();
    if (busy || (confirmation && !window.confirm(confirmation))) return;
    updateRequest(action, Object.fromEntries(new FormData(event.currentTarget)));
  }

  const today = dayInSriLanka();
  const preferredDate = request.summary.preferredDate;

  return (
    <section className="request-actions">
      {error && <p className="form-error" role="alert">{error}</p>}
      {busy && <p role="status">Saving changes.</p>}
      {actions.includes('ACCEPT') && (
        <button className="primary-link" type="button" disabled={busy} onClick={() => updateRequest('accept')}>
          Accept request
        </button>
      )}
      {actions.includes('REJECT') && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'reject')}>
          <label>Reason for rejection<textarea name="reason" rows={2} maxLength={500} required /></label>
          <button className="secondary-button" type="submit" disabled={busy}>Reject request</button>
        </form>
      )}
      {actions.includes('SCHEDULE') && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'schedule')}>
          <label>Scheduled date
            <input name="scheduledDate" type="date" min={today} defaultValue={preferredDate < today ? today : preferredDate} required />
          </label>
          <label>Collection instructions (optional)<textarea name="instructions" rows={2} maxLength={500} /></label>
          <button className="primary-link" type="submit" disabled={busy}>Confirm collection date</button>
        </form>
      )}
      {actions.includes('RECEIVE') && (
        <ReceiptForm devices={request.devices} busy={busy} onSave={(input) => updateRequest('receive', input)} />
      )}
      {actions.includes('START_PROCESSING') && (
        <button className="primary-link" type="button" disabled={busy} onClick={() => updateRequest('processing')}>
          Start processing
        </button>
      )}
      {actions.includes('RECORD_OUTCOMES') && (
        <OutcomesForm key={request.version} request={request} busy={busy} onEdit={() => setOutcomesDirty(true)}
          onSave={(input) => updateRequest('outcomes', input, 'put')} />
      )}
      {actions.includes('COMPLETE') && (
        <>
          {outcomesDirty && <p role="status">Save your outcome changes before completing.</p>}
          <button className="primary-link" type="button" disabled={busy || outcomesDirty}
            onClick={() => { if (window.confirm('Complete this collection request?')) updateRequest('complete'); }}>
            Complete request
          </button>
        </>
      )}
      {(request.canCancel || coordinatedCancellation) && (
        <form className="account-form" onSubmit={(event) => submitForm(event, 'cancel', coordinatedCancellation
          ? (request.summary.status === 'SCHEDULED'
            ? 'Cancel this scheduled handover after coordinating with the user?'
            : 'Cancel this accepted collection request?')
          : 'Cancel this collection request?')}>
          <label>{coordinatedCancellation
            ? (request.summary.status === 'SCHEDULED' ? 'Coordinated cancellation reason' : 'Cancellation reason')
            : 'Cancellation reason (optional)'}
            <textarea name="reason" rows={2} maxLength={500} required={coordinatedCancellation} />
          </label>
          <button className="secondary-button" type="submit" disabled={busy}>Cancel request</button>
        </form>
      )}
    </section>
  );
}
