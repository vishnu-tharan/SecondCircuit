import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router-dom';

export default function AboutPage() {
  return (
    <main className="page-width information-page">
      <header className="information-intro">
        <h1>About SecondCircuit</h1>
        <p>SecondCircuit is a Sri Lankan platform for the responsible handover, reuse and recycling of unwanted electronics.</p>
      </header>

      <section className="information-section" aria-labelledby="why-heading">
        <h2 id="why-heading">Why it exists</h2>
        <p>Old phones, laptops and other devices often sit unused because it can be hard to know where to take them. A clear handover process helps households, students and small organizations give those devices a second life.</p>
      </section>

      <section className="information-section" aria-labelledby="role-heading">
        <h2 id="role-heading">How SecondCircuit helps</h2>
        <p>The platform is designed to connect people with recycling centers, help them arrange pickup or drop-off, and show what happens after handover. The receiving facility handles the devices and records whether they were repaired, reused, recycled or transferred for specialized treatment.</p>
      </section>

      <Link className="primary-link" to="/recycling-guide">
        Read the recycling guide <ArrowRight size={18} aria-hidden="true" />
      </Link>
    </main>
  );
}
