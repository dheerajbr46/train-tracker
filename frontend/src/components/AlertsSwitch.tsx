import { useEffect, useState } from 'react';
import { pushState, renewPush, turnOffPush, turnOnPush, type PushState } from '../trips/pushAlerts';

/** Turns on alerts that arrive while the app is closed. */
export function AlertsSwitch() {
  const [state, setState] = useState<PushState | null>(null);
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    pushState().then(setState).catch(() => setState('unsupported'));
    renewPush().catch(() => {}); // Alerts in the app don't need it.
  }, []);

  async function change(action: () => Promise<PushState>) {
    setBusy(true);
    setFailed(false);
    try {
      setState(await action());
    } catch {
      setFailed(true);
    }
    setBusy(false);
  }

  if (state === null) return null;
  return (
    <section className="alerts-switch">
      <div>
        <strong>Alerts on this device</strong>
        <small role="status">{failed ? "That didn't work. Try again in a moment." : TEXT[state]}</small>
      </div>
      {state === 'off' && <button className="primary" disabled={busy} onClick={() => change(turnOnPush)}>{busy ? 'Turning on…' : 'Turn on'}</button>}
      {state === 'on' && <button disabled={busy} onClick={() => change(turnOffPush)}>Turn off</button>}
    </section>
  );
}

const TEXT: Record<PushState, string> = {
  on: 'On. They arrive even when the app is closed, like a message, so keep your own alarm too.',
  off: 'Hear about cancellations, delays, platform changes and your stop, even when the app is closed.',
  blocked: "Notifications are blocked. Allow them in your browser's site settings.",
  install: 'On an iPhone, first add this app to your Home Screen: tap Share, then "Add to Home Screen", and open it from there.',
  unsupported: "This browser can't show alerts while the app is closed. You still see them here.",
};
