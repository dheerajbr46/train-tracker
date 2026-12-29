import type { Trips } from '../api/trips';
import { arrivalDelay, isPast } from '../trips/tripText';
import { TripCard } from './MyTrips';

interface Props {
  shared: Trips | null;
  failed: boolean;
  onShowTrain: (number: string) => void;
}

/** Somebody else's trip, opened from a link. */
export function SharedTrip({ shared, failed, onShowTrain }: Props) {
  const trip = shared?.trips[0];
  if (!trip) {
    return failed ? (
      <div className="empty">
        <h1>This trip isn't shared</h1>
        <p>The link may have been turned off, or the trip was removed. If you're offline, try again later.</p>
      </div>
    ) : <p className="muted" role="status">Loading the trip…</p>;
  }
  return (
    <>
      <h1 className="home-title">A trip shared with you</h1>
      {isPast(trip, shared.asOf) ? (
        <p className="section-title">
          {trip.stage === 'CANCELLED' ? 'This train was cancelled.' : `Arrived at ${trip.destination.name}. ${arrivalDelay(trip)}.`}
        </p>
      ) : (
        <TripCard trip={trip} now={shared.asOf} onShowTrain={onShowTrain} />
      )}
    </>
  );
}
