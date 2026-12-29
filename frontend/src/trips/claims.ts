import type { Trip } from '../api/trips';
import type { TrainType } from '../icons/trainTypes';

const HOUR = 3_600_000;
const IRCTC_RULES = { name: 'IRCTC refund rules', url: 'https://contents.irctc.co.in/en/REFUND%20RULES%20wef%2012-Nov-15.pdf' };

export type ClaimId = 'cancelled' | 'late' | 'meal' | 'diverted' | 'short' | 'ac' | 'lowerClass' | 'connection';

export interface Claim {
  id: ClaimId;
  title: string;
  /** What the traveller gets. */
  get: string;
  /** What they have to do. */
  how: string;
  /** Until when. Null if nothing has to be done. */
  deadline: string | null;
  source: { name: string; url: string };
}

/**
 * What passengers can ask for when something goes wrong. Checked against the sources on 29 December 2026.
 * Rules change: look at the sources again before changing a deadline here.
 */
export const CLAIMS: Claim[] = [
  {
    id: 'cancelled', title: 'Your train is cancelled',
    get: 'The full fare back.',
    how: 'For an e-ticket you do nothing: the money goes back to the account you paid from. A counter ticket has to be handed in at a station.',
    deadline: null, source: IRCTC_RULES,
  },
  {
    id: 'late', title: 'Your train is more than 3 hours late and you decide not to go',
    get: 'The full fare back, with no cancellation charge. This covers confirmed, RAC and waitlisted tickets.',
    how: 'File a TDR on IRCTC and choose "Train late more than three hours and passenger not travelled". Don\'t just cancel the ticket. The delay counts at your boarding station.',
    deadline: 'Before the train actually leaves your station. Afterwards there is no refund.', source: IRCTC_RULES,
  },
  {
    id: 'meal', title: 'Your Rajdhani, Shatabdi or Duronto is 2 hours late or more',
    get: 'A free meal or snack, depending on the time of day.',
    how: 'Ask the catering staff on the train or at the station.',
    deadline: null,
    source: { name: 'Outlook Traveller', url: 'https://www.outlooktraveller.com/whats-new/indian-railways-to-offer-refunds-free-meals-for-passengers-on-delayed-trains-all-details-here' },
  },
  {
    id: 'diverted', title: 'Your train takes another route',
    get: "A refund if you don't travel, or if it no longer stops at your station.",
    how: 'File a TDR on IRCTC with the reason that fits.',
    deadline: '72 hours after the scheduled departure from your station.', source: IRCTC_RULES,
  },
  {
    id: 'short', title: 'Your train ends before your station',
    get: 'A refund, decided under the railway rules.',
    how: 'File a TDR on IRCTC.',
    deadline: '72 hours after the scheduled arrival at your station.', source: IRCTC_RULES,
  },
  {
    id: 'ac', title: "The air conditioning didn't work",
    get: 'The difference between the AC fare and the fare without AC, for that part of the journey.',
    how: 'Ask the ticket examiner on the train for a certificate, file a TDR on IRCTC, then post the certificate to them.',
    deadline: '20 hours after the train arrives at your station.', source: IRCTC_RULES,
  },
  {
    id: 'lowerClass', title: 'You had to travel in a lower class than you paid for',
    get: 'The difference in fare.',
    how: 'Ask the ticket examiner for a certificate and file a TDR on IRCTC. If this was settled when the first chart was made, the refund comes by itself.',
    deadline: '2 days after the certificate is issued.', source: IRCTC_RULES,
  },
  {
    id: 'connection', title: 'You missed your next train because this one was late',
    get: "A refund for the train you missed. This only works if you linked both tickets (PNRs) when booking.",
    how: 'File a TDR on IRCTC.',
    deadline: '3 hours after your first train arrives.', source: IRCTC_RULES,
  },
];

const WITH_FREE_MEAL: TrainType[] = ['RAJDHANI', 'SHATABDI', 'DURONTO'];

/** What applies to a trip right now, most important first. */
export function claimsNow(trip: Trip): ClaimId[] {
  if (trip.stage === 'CANCELLED' || trip.change?.kind === 'CANCELLED') return ['cancelled'];
  const claims: ClaimId[] = [];
  const boarded = trip.stage === 'ON_BOARD' || trip.stage === 'COMPLETED';
  const lateLeaving = trip.expectedDeparture - trip.scheduledDeparture;
  const lateArriving = (trip.actualArrival ?? trip.expectedArrival) - trip.scheduledArrival;
  const known = trip.live !== null && trip.live.quality !== 'STALE';

  if (!boarded && known && lateLeaving > 3 * HOUR) claims.push('late');
  if (trip.change?.kind === 'DIVERTED') claims.push('diverted');
  if (trip.change?.kind === 'PARTLY_CANCELLED') claims.push('short');
  if (trip.stage !== 'COMPLETED' && known && WITH_FREE_MEAL.includes(trip.trainType)
    && Math.max(lateLeaving, lateArriving) >= 2 * HOUR) claims.push('meal');
  if (trip.stage === 'COMPLETED' && trip.actualArrival !== null && lateArriving >= HOUR) claims.push('connection');
  return claims;
}
