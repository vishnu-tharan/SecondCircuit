import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { errorMessage } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function LoginPage() {
  const { user, status, signIn } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const returnPath = location.state?.from;
  const accountPages = ['/profile', '/center-application', '/center-profile', '/center-requests',
    '/admin/centers', '/admin/users', '/admin/requests', '/requests', '/requests/new', '/contribution'];
  const requestDetails = /^\/(?:admin\/)?requests\/[a-z0-9-]+$/i.test(returnPath ?? '');
  const destination = accountPages.includes(returnPath) || requestDetails
    ? { pathname: returnPath, search: location.state?.query ?? '' }
    : '/dashboard';

  if (user) {
    return <Navigate to={destination} replace />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (busy) return;
    const fields = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await signIn(fields.get('email').trim(), fields.get('password'));
      navigate(destination, { replace: true });
    } catch (error) {
      setError(errorMessage(error, 'Could not sign in. Please try again.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page-width account-page">
      <section className="account-panel" aria-labelledby="sign-in-heading">
        <h1 id="sign-in-heading">Sign in</h1>
        {location.state?.registered && <p className="form-success" role="status">Your account is ready. Sign in to continue.</p>}
        {error && <p className="form-error" role="alert">{error}</p>}
        <form className="account-form" onSubmit={handleSubmit}>
          <label>Email address<input name="email" type="email" autoComplete="username" maxLength={254}
            defaultValue={location.state?.email ?? ''} required /></label>
          <label>Password<input name="password" type="password" autoComplete="current-password" maxLength={72} required /></label>
          <button className="primary-link" type="submit" disabled={busy || status === 'loading'}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>
        </form>
        <p>New to SecondCircuit? <Link to="/register" state={location.state}>Create an account</Link></p>
      </section>
    </main>
  );
}
