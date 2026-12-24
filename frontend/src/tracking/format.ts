import type { PositionUpdate, StopTime } from '../api/trains';

const MINUTE = 60_000;
const clockFormat = new Intl.DateTimeFormat('en-IN', {
  hour: '2-digit', minute: '2-digit', hour12: false, timeZone: 'Asia/Kolkata',
});

export const clockTime = (epochMs: number) => clockFormat.format(epochMs);

export function duration(ms: number): string {
  const minutes = Math.max(0, Math.round(ms / MINUTE));
  if (minutes < 60) return `${minutes} min`;
  const rest = minutes % 60;
  return rest === 0 ? `${Math.floor(minutes / 60)} h` : `${Math.floor(minutes / 60)} h ${rest} min`;
}

export function delayLabel(delayMs: number): { text: string; late: boolean } {
  const minutes = Math.round(delayMs / MINUTE);
  if (minutes >= 1) return { text: `${duration(delayMs)} late`, late: true };
  if (minutes <= -1) return { text: `${duration(-delayMs)} early`, late: false };
  return { text: 'On time', late: false };
}

export function trustLabel(update: PositionUpdate): string {
  if (update.observedAt === null) return 'No reports yet, showing the timetable';
  const age = update.asOf - update.observedAt;
  const ago = age < MINUTE ? 'just now' : `${duration(age)} ago`;
  if (update.quality === 'LIVE') return `Live, reported ${ago}`;
  if (update.quality === 'ESTIMATED') return `Estimated, last reported ${ago}`;
  return `No recent signal, last reported ${ago}`;
}

/** How long the timetable has the train standing here, or null where it starts or ends. */
export function haltLabel(stop: StopTime): string | null {
  const halt = stop.scheduledDeparture - stop.scheduledArrival;
  return halt >= MINUTE ? duration(halt) : null;
}
