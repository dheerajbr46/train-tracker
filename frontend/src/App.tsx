import { useCallback, useEffect, useMemo, useState } from 'react';
import type { Area } from './api/trains';
import { NearbyTrains } from './components/NearbyTrains';
import { TrainPanel } from './components/TrainPanel';
import { TrainSearch } from './components/TrainSearch';
import { useLocation } from './location/useLocation';
import { TrainMap } from './map/TrainMap';
import { useMapTrains } from './tracking/useMapTrains';
import { useTrain } from './tracking/useTrain';

const trainInUrl = () => new URLSearchParams(window.location.search).get('train');

export function App() {
  const [number, setNumber] = useState(trainInUrl);
  const [following, setFollowing] = useState(false);
  const [area, setArea] = useState<Area | null>(null);
  const { location, locate } = useLocation();
  const { details, update, connected, failed, retry } = useTrain(number);
  const mapTrains = useMapTrains(number ? null : area);

  // The address always points at the train on screen, so it can be shared, bookmarked and reloaded.
  useEffect(() => {
    const onBack = () => {
      setFollowing(false);
      setNumber(trainInUrl());
    };
    window.addEventListener('popstate', onBack);
    return () => window.removeEventListener('popstate', onBack);
  }, []);

  const select = useCallback((next: string | null) => {
    if (next === trainInUrl()) return;
    window.history.pushState(null, '', next ? `?train=${encodeURIComponent(next)}` : window.location.pathname);
    setFollowing(false);
    setNumber(next);
  }, []);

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
          <button className="back" onClick={() => select(null)}>
            All trains
          </button>
        )}
        {!number ? (
          <NearbyTrains view={mapTrains.view} failed={mapTrains.failed} centre={centre} location={location} onSelect={select} />
        ) : failed ? (
          <div className="empty">
            <h1>Couldn't load this train</h1>
            <p>It may not exist, or the server may be unreachable.</p>
            <button onClick={retry}>Try again</button>
          </div>
        ) : details ? (
          <TrainPanel details={details} update={update} connected={connected} />
        ) : (
          <p className="muted">Loading train…</p>
        )}
      </aside>
    </div>
  );
}

const NO_TRAINS: never[] = [];
