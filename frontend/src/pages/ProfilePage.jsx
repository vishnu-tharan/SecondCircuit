import { useState } from 'react';
import { errorMessage } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';

const editableFields = [
  { name: 'name', label: 'Full name', autoComplete: 'name', maxLength: 100 },
  { name: 'phone', label: 'Phone number', type: 'tel', autoComplete: 'tel', maxLength: 25 },
  { name: 'district', label: 'District', autoComplete: 'address-level1', maxLength: 80 },
  { name: 'town', label: 'Town', autoComplete: 'address-level2', maxLength: 100 },
];

export default function ProfilePage() {
  const { user, updateProfile } = useAuth();
  const [busy, setBusy] = useState(false);
  const [success, setSuccess] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  async function handleSubmit(event) {
    event.preventDefault();
    if (busy) return;
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError('');
    setFieldErrors({});
    setSuccess(false);
    try {
      await updateProfile(values);
      setSuccess(true);
    } catch (error) {
      setError(errorMessage(error, 'Could not save your profile. Please try again.'));
      setFieldErrors(error.response?.data?.fields ?? {});
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="account-panel" aria-labelledby="profile-heading">
      <h1 id="profile-heading">Your profile</h1>
      {success && <p className="form-success" role="status">Profile saved.</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      <form key={`${user.name}|${user.phone}|${user.district}|${user.town}`}
        className="account-form" onSubmit={handleSubmit} onChange={() => setSuccess(false)}>
        <label>Email address<input type="email" value={user.email} readOnly /></label>
        {editableFields.map((field) => (
          <label key={field.name}>
            {field.label}
            <input name={field.name} type={field.type ?? 'text'} autoComplete={field.autoComplete}
              maxLength={field.maxLength} defaultValue={user[field.name]} required />
            {fieldErrors[field.name] && <span className="field-error">{fieldErrors[field.name]}</span>}
          </label>
        ))}
        <button className="primary-link" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save changes'}</button>
      </form>
    </section>
  );
}
