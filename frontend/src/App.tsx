import { useCallback, useEffect, useMemo, useState } from 'react';
import type { Area } from './api/trains';
import { MyTrips } from './components/MyTrips';
import { NearbyTrains } from './components/NearbyTrains';
import { TrainPanel } from './components/TrainPanel';
import { TrainSearch } from './components/TrainSearch';
import { useLocation } from './location/useLocation';
import { TrainMap } from './map/TrainMap';
import { useMapTrains } from './tracking/useMapTrains';
import { useTrain } from './tracking/useTrain';
import { useTrips } from './trips/useTrips';

interface Page {
  train: string | null;
  tab: 'trains' | 'trips';
}

function pageInUrl(): Page {
  const query = new URLSearchParams(window.location.search);
  return { train: query.get('train'), tab: query.get('view') === 'trips' ? 'trips' : 'trains' };
}

function urlOf({ train, tab }: Page): string {
  if (train) return `?train=${encodeURIComponent(train)}`;
  return tab === 'trips' ? '?view=trips' : window.location.pathname;
}

export function App() {
  const [page, setPage] = useState(pageInUrl);
  const { train: number, tab } = page;
  const [following, setFollowing] = useState(false);
  const [area, setArea] = useState<Area | null>(null);
  const { location, locate } = useLocation();
  const { details, update, connected, failed, retry } = useTrain(number);
  const mapTrains = useMapTrains(number ? null : area);
  const { saved, failed: tripsFailed, reload } = useTrips();
  const activeTrips = saved?.trips.filter((trip) => trip.stage !== 'COMPLETED') ?? [];
  // Only while it's being followed, because a later trip is on a different run of the same train.
  const trip = activeTrips.find((t) => t.trainNumber === number && t.live && t.stage !== 'UPCOMING') ?? null;
  const myStation = trip && (trip.stage === 'ON_BOARD' ? trip.destination : trip.boarding).code;

  // The address always points at the train on screen, so it can be shared, bookmarked and reloaded.
  useEffect(() => {
    const onBack = () => {
      setFollowing(false);
      setPage(pageInUrl());
    };
    window.addEventListener('popstate', onBack);
    return () => window.removeEventListener('popstate', onBack);
  }, []);

  const open = useCallback((next: Page) => {
    if (urlOf(next) === urlOf(pageInUrl())) return;
    window.history.pushState(null, '', urlOf(next));
    setFollowing(false);
    setPage(next);
  }, []);
  const select = useCallback((train: string) => open({ train, tab: 'trains' }), [open]);

  const centre = useMemo(
    () => area && { lat: (area.south + area.north) / 2, lng: (area.west + area.east) / 2 },
    [area],
  );

  return (
    <div className="app">
      <main className="map-area">
        <TrainMap
          selected={number}
          details={details}
          update={update}
          trains={mapTrains.view?.trains ?? NO_TRAINS}
          userPosition={location.position}
          pinnedStation={myStation}
          following={following}
          onFollowingChange={setFollowing}
          onAreaChange={setArea}
          onSelect={select}
        />
        <TrainSearch onSelect={select} />
        {!number && location.status !== 'found' && (
          <button className="map-button" onClick={locate} disabled={location.status === 'asking'}>
            {location.status === 'asking' ? 'Finding you…' : 'Trains near me'}
          </button>
        )}
        {number && update && (
          <button className="map-button" aria-pressed={following} onClick={() => setFollowing(!following)}>
            {following ? 'Following' : 'Follow train'}
          </button>
        )}
      </main>
      <aside className="panel" aria-label={number ? 'Train details' : 'Trains'}>
        {number && (
          <button className="back" onClick={() => open({ train: null, tab: 'trains' })}>
            All trains
          </button>
        )}
        {!number && (
          <nav className="tabs" aria-label="Views">
            <button aria-current={tab === 'trains' ? 'page' : undefined} onClick={() => open({ train: null, tab: 'trains' })}>Trains</button>
            <button aria-current={tab === 'trips' ? 'page' : undefined} onClick={() => open({ train: null, tab: 'trips' })}>
              My trips{activeTrips.length > 0 && <span className="count">{activeTrips.length}</span>}
            </button>
          </nav>
        )}
        {!number && tab === 'trips' ? (
          <MyTrips saved={saved} failed={tripsFailed} onChanged={reload} onShowTrain={(t) => select(t.trainNumber)} />
        ) : !number ? (
          <NearbyTrains view={mapTrains.view} failed={mapTrains.failed} centre={centre} location={location} onSelect={select} />
        ) : failed ? (
          <div className="empty">
            <h1>Couldn't load this train</h1>
            <p>It may not exist, or the server may be unreachable.</p>
            <button onClick={retry}>Try again</button>
          </div>
        ) : details ? (
          <TrainPanel
            key={details.number}
            details={details}
            update={update}
            connected={connected}
            trip={trip}
            onTripSaved={() => {
              reload();
              open({ train: null, tab: 'trips' });
            }}
          />
        ) : (
          <p className="muted">Loading train…</p>
        )}
      </aside>
    </div>
  );
}

const NO_TRAINS: never[] = [];
