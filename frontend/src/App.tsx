import { useCallback, useEffect, useMemo, useState } from 'react';
import { fetchReplay } from './api/explore';
import type { Area } from './api/trains';
import { Explore } from './components/Explore';
import { Legend } from './components/Legend';
import { MapFilter } from './components/MapFilter';
import { MyTrips } from './components/MyTrips';
import { NearbyTrains } from './components/NearbyTrains';
import { ReplayBar } from './components/ReplayBar';
import { Sheet, type SheetSize } from './components/Sheet';
import { TrainPanel } from './components/TrainPanel';
import { TrainSearch } from './components/TrainSearch';
import { ReplayFrames } from './explore/replayFrames';
import { ReplayPlayer } from './explore/replayPlayer';
import { typesIn, type TrainFilter } from './icons/trainGroups';
import { useLocation } from './location/useLocation';
import { TrainMap } from './map/TrainMap';
import { useMapTrains } from './tracking/useMapTrains';
import { useTrain } from './tracking/useTrain';
import { useTrips } from './trips/useTrips';

interface Page {
  train: string | null;
  tab: Tab;
}

type Tab = 'trains' | 'explore' | 'trips';
const TABS: { id: Tab; label: string }[] = [
  { id: 'trains', label: 'Map' },
  { id: 'explore', label: 'All India' },
  { id: 'trips', label: 'My trips' },
];

function pageInUrl(): Page {
  const query = new URLSearchParams(window.location.search);
  const view = query.get('view');
  return { train: query.get('train'), tab: TABS.find((tab) => tab.id === view)?.id ?? 'trains' };
}

function urlOf({ train, tab }: Page): string {
  if (train) return `?train=${encodeURIComponent(train)}`;
  return tab === 'trains' ? window.location.pathname : `?view=${tab}`;
}

export function App() {
  const [page, setPage] = useState(pageInUrl);
  const { train: number, tab } = page;
  /** Where the back button of a train leads. */
  const [cameFrom, setCameFrom] = useState<Tab>(tab);
  const [size, setSize] = useState<SheetSize>('half');
  const [filter, setFilter] = useState<TrainFilter>(null);
  const [countryView, setCountryView] = useState(0);
  const showCountry = () => setCountryView((before) => before + 1);
  const types = useMemo(() => typesIn(filter), [filter]);
  const [following, setFollowing] = useState(false);
  const [area, setArea] = useState<Area | null>(null);
  const { location, locate } = useLocation();
  const { details, update, connected, failed, retry } = useTrain(number);
  const replay = useReplay(types);
  const mapTrains = useMapTrains(number || replay.player ? null : area, types);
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
    if (!next.train) setCameFrom(next.tab);
  }, []);
  const { close: closeReplay } = replay;
  const select = useCallback(
    (train: string) => {
      closeReplay();
      setSize((now) => (now === 'full' ? 'half' : now));
      open({ train, tab: 'trains' });
    },
    [open, closeReplay],
  );
  const showOnMap = (next: TrainFilter) => {
    setFilter(next);
    showCountry();
    setSize((now) => (now === 'full' ? 'half' : now));
  };

  const centre = useMemo(
    () => area && { lat: (area.south + area.north) / 2, lng: (area.west + area.east) / 2 },
    [area],
  );

  return (
    <div className="app" data-sheet={size}>
      <main className="map-area">
        <TrainMap
          selected={number}
          details={details}
          update={update}
          view={mapTrains.view}
          replay={replay.player}
          userPosition={location.position}
          pinnedStation={myStation}
          countryView={countryView}
          following={following}
          onFollowingChange={setFollowing}
          onAreaChange={setArea}
          onSelect={select}
        />
        <TrainSearch onSelect={select} />
        {!number && <MapFilter filter={filter} onChange={setFilter} />}
        {replay.player && <ReplayBar player={replay.player} onClose={replay.close} />}
        {!number && !replay.player && (
          <div className="map-actions">
            {location.status !== 'found' && (
              <button className="map-button" onClick={locate} disabled={location.status === 'asking'}>
                {location.status === 'asking' ? 'Finding you…' : 'Trains near me'}
              </button>
            )}
            <Legend />
          </div>
        )}
        {number && update && (
          <button className="map-button" aria-pressed={following} onClick={() => setFollowing(!following)}>
            {following ? 'Following' : 'Follow train'}
          </button>
        )}
      </main>
      <Sheet label={number ? 'Train details' : 'Trains'} size={size} onSize={setSize}>
        {number && (
          <button className="back" onClick={() => open({ train: null, tab: cameFrom })}>
            Back
          </button>
        )}
        {!number && (
          <nav className="tabs" aria-label="Views">
            {TABS.map(({ id, label }) => (
              <button
                key={id}
                aria-current={tab === id ? 'page' : undefined}
                onClick={() => {
                  open({ train: null, tab: id });
                  if (id === 'explore' && tab !== 'explore') showCountry();
                }}
              >
                {label}
                {id === 'trips' && activeTrips.length > 0 && <span className="count">{activeTrips.length}</span>}
              </button>
            ))}
          </nav>
        )}
        {!number && tab === 'trips' ? (
          <MyTrips saved={saved} failed={tripsFailed} onChanged={reload} onShowTrain={(t) => select(t.trainNumber)} />
        ) : !number && tab === 'explore' ? (
          <Explore
            filter={filter}
            onFilter={showOnMap}
            onSelect={select}
            replayState={replay.state}
            onReplay={() => {
              setSize((now) => (now === 'full' ? 'half' : now));
              replay.start();
            }}
          />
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
      </Sheet>
    </div>
  );
}

type ReplayState = 'closed' | 'loading' | 'open' | 'empty' | 'failed';

/** Yesterday until now, played on the map. */
function useReplay(types: string[]) {
  const [state, setState] = useState<ReplayState>('closed');
  const [player, setPlayer] = useState<ReplayPlayer | null>(null);

  useEffect(() => {
    if (player) player.types = types;
  }, [player, types]);
  useEffect(() => () => player?.destroy(), [player]);

  const start = useCallback(() => {
    setState('loading');
    fetchReplay(new AbortController().signal)
      .then((replay) => {
        if (replay.frames.length < 2) {
          setState('empty');
          return;
        }
        setPlayer(new ReplayPlayer(new ReplayFrames(replay)));
        setState('open');
      })
      .catch(() => setState('failed'));
  }, []);
  const close = useCallback(() => {
    setPlayer(null);
    setState('closed');
  }, []);

  return { state, player, start, close };
}
