import { useEffect, useState } from 'react';
import api from '../api.js';

const recyclingSteps = [
  { title: 'Sort your devices', description: 'Set aside unwanted phones, computers, cables and other electronics.' },
  { title: 'Arrange a handover', description: 'Check what a recycling center accepts and whether it offers pickup or drop-off.' },
  { title: 'Follow the outcome', description: 'See which devices were repaired, reused or sent for recycling.' },
];

const connectionMessages = {
  checking: 'Checking service connection…',
  connected: 'Service and database connected',
  databaseOffline: 'Database temporarily unavailable',
  serviceOffline: 'Service temporarily unavailable',
};

export default function HomePage() {
  const [connection, setConnection] = useState('checking');

  useEffect(() => {
    const controller = new AbortController();

    api.get('/health', { signal: controller.signal })
      .then(({ data }) => {
        const isConnected = data?.status === 'UP' && data?.mongodb === 'UP';
        setConnection(isConnected ? 'connected' : 'serviceOffline');
      })
      .catch((error) => {
        if (controller.signal.aborted) {
          return;
        }
        const databaseIsOffline = error.response?.status === 503
          && error.response.data?.mongodb === 'DOWN';
        setConnection(databaseIsOffline ? 'databaseOffline' : 'serviceOffline');
      });

    return () => controller.abort();
  }, []);

  return (
    <>
      <header className="site-header">
        <div className="page-width header-content">
          <a className="wordmark" href="/">
            <span className="brand-mark" aria-hidden="true" />
            SecondCircuit
          </a>
          <nav aria-label="Main navigation">
            <a href="#how-it-works">How it works</a>
          </nav>
        </div>
      </header>

      <main className="page-width">
        <section className="hero" aria-labelledby="home-heading">
          <h1 id="home-heading">
            Old devices.<br />
            <span>New possibilities.</span>
          </h1>
          <p>Give your unused electronics a second life through responsible collection, repair, reuse and recycling.</p>
          <a className="primary-link" href="#how-it-works">See the recycling process <span aria-hidden="true">↓</span></a>
        </section>

        <section className="process" id="how-it-works" aria-labelledby="process-heading">
          <h2 id="process-heading">How it works</h2>
          <ol className="process-list">
            {recyclingSteps.map((step) => (
              <li key={step.title}>
                <h3>{step.title}</h3>
                <p>{step.description}</p>
              </li>
            ))}
          </ol>
        </section>
      </main>

      <footer className="site-footer">
        <div className="page-width footer-content">
          <span>SecondCircuit</span>
          <p className="connection-status" data-connection={connection} role="status">
            <span className="status-dot" aria-hidden="true" />
            {connectionMessages[connection]}
          </p>
        </div>
      </footer>
    </>
  );
}
