import { BatteryWarning } from 'lucide-react';

const facilityDirectory = 'https://www.cea.lk/web/authorized-hazardous-waste-management-facilities-in-sri-lanka?lang=en';
const recyclingAdvice = 'https://www.epa.gov/recycle/electronics-donation-and-recycling';
const batteryAdvice = 'https://www.epa.gov/recycle/frequent-questions-lithium-ion-batteries';

export default function RecyclingGuidePage() {
  return (
    <main className="page-width information-page">
      <header className="information-intro">
        <h1>Responsible recycling guide</h1>
        <p>Prepare your devices and find an appropriate facility before pickup or drop-off.</p>
      </header>

      <aside className="guide-notice" aria-labelledby="battery-heading">
        <BatteryWarning size={25} aria-hidden="true" />
        <div>
          <h2 id="battery-heading">Swollen, leaking or damaged battery?</h2>
          <p>Contact an authorized facility or the device manufacturer for instructions before moving or handing over the device. Avoid opening or dismantling the battery.</p>
          <a href={batteryAdvice}>Battery safety guidance</a>
        </div>
      </aside>

      <section className="information-section" aria-labelledby="reuse-heading">
        <h2 id="reuse-heading">Check whether the device can be reused</h2>
        <p>If the device works, ask about reuse or donation. If it can be repaired, ask the facility whether it offers that option before arranging recycling.</p>
      </section>

      <section className="information-section" aria-labelledby="prepare-heading">
        <h2 id="prepare-heading">Protect your personal information</h2>
        <p>Where it is safe to use the device, back up the files you want to keep and follow the manufacturer’s instructions for removing personal data. Keep device passwords private. If the device cannot be turned on safely, ask the receiving facility about its data handling process.</p>
        <a href={recyclingAdvice}>Electronics donation and recycling guidance</a>
      </section>

      <section className="information-section" aria-labelledby="facility-heading">
        <h2 id="facility-heading">Contact an authorized facility</h2>
        <p>Check the Central Environmental Authority’s current list, then call the facility to confirm the devices it accepts and how to hand them over. Follow its instructions for batteries and damaged devices. Keep electronics and batteries out of household bins and away from open burning.</p>
        <a href={facilityDirectory}>Central Environmental Authority’s facilities list</a>
      </section>
    </main>
  );
}
