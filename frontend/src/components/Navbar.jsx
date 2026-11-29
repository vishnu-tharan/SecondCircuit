import { useState } from 'react';
import { Recycle } from 'lucide-react';
import { Link, NavLink } from 'react-router-dom';
import { errorMessage } from '../api.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function Navbar() {
  const { user, status, signOut } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function handleSignOut() {
    setBusy(true);
    setError('');
    try {
      await signOut();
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
          <span className="brand-mark"><Recycle size={20} aria-hidden="true" /></span>
          SecondCircuit
        </Link>
        <nav className="site-nav" aria-label="Main navigation">
          <NavLink to="/centers">Recycling centers</NavLink>
          <NavLink to="/about">About</NavLink>
          <NavLink to="/recycling-guide">Recycling guide</NavLink>
          {user ? (
            <>
              <NavLink to="/dashboard">Dashboard</NavLink>
              <button className="secondary-button" type="button" onClick={handleSignOut} disabled={busy}>
                {busy ? 'Signing out…' : 'Sign out'}
              </button>
            </>
          ) : status !== 'loading' && <NavLink to="/sign-in">Sign in</NavLink>}
        </nav>
      </div>
      {error && <p className="page-width form-error" role="alert">{error}</p>}
    </header>
  );
}
