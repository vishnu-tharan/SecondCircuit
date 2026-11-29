import { useState } from 'react';
import { errorMessage, sendWithCsrf } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { sriLankaDistricts } from '../districts.js';

export default function ProfilePage() {
  const { user, updateProfile, refreshSession } = useAuth();
  const [busy, setBusy] = useState(false);
  const [success, setSuccess] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const [passwordBusy, setPasswordBusy] = useState(false);
  const [passwordSuccess, setPasswordSuccess] = useState(false);
  const [passwordError, setPasswordError] = useState('');
  const [passwordFieldErrors, setPasswordFieldErrors] = useState({});

  const districts = user.district && !sriLankaDistricts.includes(user.district)
    ? [user.district, ...sriLankaDistricts]
    : sriLankaDistricts;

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

  async function handlePasswordSubmit(event) {
    event.preventDefault();
    if (passwordBusy) return;
    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    setPasswordError('');
    setPasswordFieldErrors({});
    setPasswordSuccess(false);
    if (values.newPassword !== values.confirmPassword) {
      setPasswordFieldErrors({ confirmPassword: 'The new passwords do not match.' });
      return;
    }
    setPasswordBusy(true);
    try {
      await sendWithCsrf('put', '/api/users/password', values);
      form.reset();
      setPasswordSuccess(true);
    } catch (error) {
      if (error.response?.status === 401) await refreshSession();
      else {
        setPasswordError(errorMessage(error, 'Could not update your password. Please try again.'));
        setPasswordFieldErrors(error.response?.data?.fields ?? {});
      }
    } finally {
      setPasswordBusy(false);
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
        <label>
          Full name
          <input name="name" autoComplete="name" maxLength={100} defaultValue={user.name} required />
          {fieldErrors.name && <span className="field-error">{fieldErrors.name}</span>}
        </label>
        <label>
          Phone number
          <input name="phone" type="tel" autoComplete="tel" maxLength={25} defaultValue={user.phone} required />
          {fieldErrors.phone && <span className="field-error">{fieldErrors.phone}</span>}
        </label>
        <label>
          District
          <select name="district" defaultValue={user.district ?? ''} required>
            <option value="" disabled>Select a district</option>
            {districts.map((district) => <option key={district} value={district}>{district}</option>)}
          </select>
          {fieldErrors.district && <span className="field-error">{fieldErrors.district}</span>}
        </label>
        <label>
          Town
          <input name="town" autoComplete="address-level2" maxLength={100} defaultValue={user.town} required />
          {fieldErrors.town && <span className="field-error">{fieldErrors.town}</span>}
        </label>
        <button className="primary-link" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save changes'}</button>
      </form>

      <section className="profile-section" aria-labelledby="password-heading">
        <h2 id="password-heading">Change password</h2>
        {passwordSuccess && <p className="form-success" role="status">Password updated.</p>}
        {passwordError && <p className="form-error" role="alert">{passwordError}</p>}
        <form className="account-form" onSubmit={handlePasswordSubmit} onChange={() => setPasswordSuccess(false)}>
          <label>
            Current password
            <input name="currentPassword" type="password" autoComplete="current-password" maxLength={72} required />
            {passwordFieldErrors.currentPassword && <span className="field-error">{passwordFieldErrors.currentPassword}</span>}
          </label>
          <label>
            New password
            <input name="newPassword" type="password" autoComplete="new-password" minLength={10} maxLength={72}
              aria-describedby="new-password-hint" required />
            <span className="form-hint" id="new-password-hint">Use at least 10 characters.</span>
            {passwordFieldErrors.newPassword && <span className="field-error">{passwordFieldErrors.newPassword}</span>}
          </label>
          <label>
            Confirm new password
            <input name="confirmPassword" type="password" autoComplete="new-password" maxLength={72} required />
            {passwordFieldErrors.confirmPassword && <span className="field-error" role="alert">{passwordFieldErrors.confirmPassword}</span>}
          </label>
          <button className="secondary-button" type="submit" disabled={passwordBusy}>
            {passwordBusy ? 'Updating…' : 'Update password'}
          </button>
        </form>
      </section>
    </section>
  );
}
