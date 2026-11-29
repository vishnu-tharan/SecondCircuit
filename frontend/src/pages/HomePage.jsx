import {
  ArrowDown, ArrowRight, BatteryCharging, Cable, Cpu, Keyboard, Laptop,
  Monitor, PackageCheck, Printer, Recycle, Router, Server, Smartphone,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import electronicsReuse from '../assets/electronics-reuse.webp';

const recyclingSteps = [
  { icon: Laptop, title: 'Sort your devices', description: 'List what you have and note which devices still work.' },
  { icon: PackageCheck, title: 'Arrange a handover', description: 'Ask a recycling center what it accepts and whether it offers pickup or drop-off.' },
  { icon: Recycle, title: 'Give devices a second life', description: 'Working devices may be reused. A facility can assess others for repair or recycling.' },
];

const deviceCategories = [
  { icon: Smartphone, label: 'Mobile phones' },
  { icon: Laptop, label: 'Laptops and tablets' },
  { icon: Server, label: 'Desktop computers' },
  { icon: Monitor, label: 'Monitors' },
  { icon: Printer, label: 'Printers and scanners' },
  { icon: Keyboard, label: 'Computer accessories' },
  { icon: Router, label: 'Network equipment' },
  { icon: Cable, label: 'Chargers and cables' },
  { icon: BatteryCharging, label: 'Batteries' },
  { icon: Cpu, label: 'Other electronics' },
];

export default function HomePage() {
  return (
    <main className="page-width public-main">
      <section className="hero" aria-labelledby="home-heading">
        <div className="hero-copy">
          <h1 id="home-heading">Old devices.<br /><span>New possibilities.</span></h1>
          <p>Give your unused electronics a second life through responsible collection, repair, reuse and recycling.</p>
          <div className="hero-actions">
            <Link className="primary-link" to="/recycling-guide">
              Read the recycling guide <ArrowRight size={18} aria-hidden="true" />
            </Link>
            <a className="text-link" href="#how-it-works">
              See how it works <ArrowDown size={16} aria-hidden="true" />
            </a>
          </div>
        </div>
        <img className="hero-photo" src={electronicsReuse}
          width="1280" height="853" fetchPriority="high"
          alt="A smartphone and small repair tools on a workbench" />
      </section>

      <section className="public-section" id="how-it-works" aria-labelledby="process-heading">
        <h2 id="process-heading">How it works</h2>
        <ol className="process-list">
          {recyclingSteps.map(({ icon: Icon, title, description }) => (
            <li key={title}>
              <Icon className="step-icon" size={23} aria-hidden="true" />
              <h3>{title}</h3>
              <p>{description}</p>
            </li>
          ))}
        </ol>
      </section>

      <section className="public-section" aria-labelledby="categories-heading">
        <h2 id="categories-heading">What can I recycle?</h2>
        <p className="section-description">Acceptance varies by facility. Confirm which items it takes before you arrange a handover.</p>
        <ul className="device-list">
          {deviceCategories.map(({ icon: Icon, label }) => (
            <li key={label}><Icon size={21} aria-hidden="true" /> {label}</li>
          ))}
        </ul>
      </section>
    </main>
  );
}
