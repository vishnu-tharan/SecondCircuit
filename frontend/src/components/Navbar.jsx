import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { errorMessage } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function Navbar() {
  const { user, status, signOut } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function handleSignOut() {
    setBusy(true);
    setError('');
    try {
      await signOut();
      navigate('/', { replace: true });
    } catch (error) {
      setError(errorMessage(error, 'Could not sign out. Please try again.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <header className="site-header">
      <div className="page-width header-content">
        <Link className="wordmark" to="/">
          <span className="brand-mark" aria-hidden="true" />
          SecondCircuit
        </Link>
        <nav className="site-nav" aria-label="Main navigation">
          <a href="/#how-it-works">How it works</a>
          {user ? (
            <>
              <Link to="/dashboard">Dashboard</Link>
              <button className="secondary-button" type="button" onClick={handleSignOut} disabled={busy}>
                {busy ? 'Signing out…' : 'Sign out'}
              </button>
            </>
          ) : status !== 'loading' && <Link to="/sign-in">Sign in</Link>}
        </nav>
      </div>
      {error && <p className="page-width form-error" role="alert">{error}</p>}
    </header>
  );
}
