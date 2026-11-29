import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { errorMessage, sendWithCsrf } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { sriLankaDistricts } from '../districts.js';

export default function RegisterPage() {
  const { user, status } = useAuth();
  const navigate = useNavigate();
  const { state } = useLocation();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  if (user) {
    return <Navigate to="/dashboard" replace />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (busy) return;
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setError('');
    setFieldErrors({});
    if (values.password !== values.confirmPassword) {
      setFieldErrors({ confirmPassword: 'The passwords do not match.' });
      return;
    }
    setBusy(true);
    try {
      const { data } = await sendWithCsrf('post', '/api/auth/register', values);
      navigate('/sign-in', { replace: true, state: { from: state?.from, query: state?.query, registered: true, email: data.email } });
    } catch (error) {
      setError(errorMessage(error, 'Could not create your account. Please try again.'));
      setFieldErrors(error.response?.data?.fields ?? {});
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page-width account-page">
      <section className="account-panel" aria-labelledby="register-heading">
        <h1 id="register-heading">Create an account</h1>
        {error && <p className="form-error" role="alert">{error}</p>}
        <form className="account-form" onSubmit={handleSubmit}>
          <label>Full name<input name="name" autoComplete="name" maxLength={100} required />
            {fieldErrors.name && <span className="field-error">{fieldErrors.name}</span>}</label>
          <label>Email address<input name="email" type="email" autoComplete="email" maxLength={254} required />
            {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}</label>
          <label>Phone number<input name="phone" type="tel" autoComplete="tel" maxLength={25} required />
            {fieldErrors.phone && <span className="field-error">{fieldErrors.phone}</span>}</label>
          <div className="form-row">
            <label>District
              <select name="district" defaultValue="" required>
                <option value="" disabled>Select a district</option>
                {sriLankaDistricts.map((district) => <option key={district} value={district}>{district}</option>)}
              </select>
              {fieldErrors.district && <span className="field-error">{fieldErrors.district}</span>}
            </label>
            <label>Town<input name="town" autoComplete="address-level2" maxLength={100} required />
              {fieldErrors.town && <span className="field-error">{fieldErrors.town}</span>}</label>
          </div>
          <label>Password<input name="password" type="password" autoComplete="new-password" minLength={10} maxLength={72}
            aria-describedby="password-hint" required />
            <span className="form-hint" id="password-hint">Use at least 10 characters.</span>
            {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}</label>
          <label>Confirm password<input name="confirmPassword" type="password" autoComplete="new-password" maxLength={72} required />
            {fieldErrors.confirmPassword && <span className="field-error" role="alert">{fieldErrors.confirmPassword}</span>}</label>
          <button className="primary-link" type="submit" disabled={busy || status === 'loading'}>
            {busy ? 'Creating account…' : 'Create account'}
          </button>
        </form>
        <p>Already have an account? <Link to="/sign-in" state={state}>Sign in</Link></p>
      </section>
    </main>
  );
}
