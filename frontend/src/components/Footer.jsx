import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import api from '../api.js';

const connectionMessages = {
  checking: 'Checking service connection.',
  connected: 'Service and database connected',
  databaseOffline: 'Database temporarily unavailable',
  serviceOffline: 'Service temporarily unavailable',
};

export default function Footer() {
  const isHomepage = useLocation().pathname === '/';
  const [connection, setConnection] = useState('checking');

  useEffect(() => {
    if (!isHomepage) return;
    const controller = new AbortController();
    setConnection('checking');

    api.get('/api/health', { signal: controller.signal })
      .then(({ data }) => {
        const isConnected = data?.status === 'UP' && data?.mongodb === 'UP';
        setConnection(isConnected ? 'connected' : 'serviceOffline');
      })
      .catch((error) => {
        if (controller.signal.aborted) return;
        const databaseIsOffline = error.response?.status === 503
          && error.response.data?.mongodb === 'DOWN';
        setConnection(databaseIsOffline ? 'databaseOffline' : 'serviceOffline');
      });

    return () => controller.abort();
  }, [isHomepage]);

  return (
    <footer className="site-footer">
      <div className="page-width footer-content">
        <div>
          <Link className="wordmark" to="/">SecondCircuit</Link>
          {isHomepage && (
            <p className="connection-status" data-connection={connection} role="status">
              <span className="status-dot" aria-hidden="true" />
              {connectionMessages[connection]}
            </p>
          )}
        </div>
        <nav aria-label="Footer navigation">
          <Link to="/centers">Recycling centers</Link>
          <Link to="/about">About</Link>
          <Link to="/recycling-guide">Recycling guide</Link>
        </nav>
      </div>
    </footer>
  );
}
