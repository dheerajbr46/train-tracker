import { useEffect, useRef, useState } from 'react';
import type { Area, LatLng, MapTrain, PositionUpdate, TrainDetails } from '../api/trains';
import { MAP_UPDATE_MS } from '../tracking/useMapTrains';
import { followZoom } from './followZoom';
import { loadGoogleMaps, mapId, mapsKey } from './googleMaps';
import { MapTrainsLayer } from './mapTrainsLayer';
import { SelectedTrainLayer } from './selectedTrainLayer';

const INDIA = { south: 7.5, west: 68, north: 35.5, east: 97.5 };
const NEARBY_ZOOM = 9;

interface Props {
  selected: string | null;
  details: TrainDetails | null;
  update: PositionUpdate | null;
  trains: MapTrain[];
  userPosition: LatLng | null;
  /** Code of a station to label on the chosen train's route. */
  pinnedStation: string | null;
  following: boolean;
  onFollowingChange: (following: boolean) => void;
  onAreaChange: (area: Area) => void;
  onSelect: (number: string) => void;
}

export function TrainMap(props: Props) {
  const { selected, details, update, trains, userPosition, pinnedStation, following, onFollowingChange, onAreaChange, onSelect } = props;
  const clockRate = update?.clockRate ?? 1;
  const container = useRef<HTMLDivElement>(null);
  const [map, setMap] = useState<google.maps.Map | null>(null);
  const [failed, setFailed] = useState(false);
  const selectedLayer = useRef<SelectedTrainLayer | null>(null);
  const trainsLayer = useRef<MapTrainsLayer | null>(null);

  useEffect(() => {
    if (!mapsKey) return;
    let cancelled = false;
    const listeners: google.maps.MapsEventListener[] = [];
    loadGoogleMaps()
      .then(() => {
        if (cancelled || !container.current) return;
        const created = new google.maps.Map(container.current, {
          center: { lat: 22, lng: 82 },
          zoom: 5,
          mapId,
          disableDefaultUI: true,
          zoomControl: true,
          clickableIcons: false,
          gestureHandling: 'greedy',
          colorScheme: google.maps.ColorScheme.FOLLOW_SYSTEM,
        });
        listeners.push(
          created.addListener('dragstart', () => onFollowingChange(false)),
          created.addListener('idle', () => {
            const bounds = created.getBounds();
            if (bounds) onAreaChange(bounds.toJSON());
          }),
        );
        created.fitBounds(INDIA, 0);
        setMap(created);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
      listeners.forEach((listener) => listener.remove());
    };
  }, [onFollowingChange, onAreaChange]);

  // All trains, shown until one is chosen.
  useEffect(() => {
    if (!map || selected) return;
    const layer = new MapTrainsLayer(map, MAP_UPDATE_MS, onSelect);
    trainsLayer.current = layer;
    return () => {
      layer.destroy();
      trainsLayer.current = null;
    };
  }, [map, selected, onSelect]);

  useEffect(() => trainsLayer.current?.show(trains), [map, selected, trains]);

  // The chosen train.
  useEffect(() => {
    if (!map || !details) return;
    const layer = new SelectedTrainLayer(map, details);
    selectedLayer.current = layer;
    return () => {
      layer.destroy();
      selectedLayer.current = null;
    };
  }, [map, details]);

  useEffect(() => selectedLayer.current?.pin(pinnedStation), [map, details, pinnedStation]);

  useEffect(() => {
    if (update) selectedLayer.current?.update(update);
  }, [map, details, update]);

  useEffect(() => {
    if (selectedLayer.current) selectedLayer.current.following = following;
    if (map && following) map.setZoom(Math.max(map.getZoom() ?? 0, followZoom(clockRate)));
  }, [map, details, following, clockRate]);

  useEffect(() => {
    if (!map || !userPosition) return;
    const content = document.createElement('div');
    content.className = 'you-are-here';
    const marker = new google.maps.marker.AdvancedMarkerElement({ map, position: userPosition, content, title: 'You are here', zIndex: 5 });
    return () => {
      marker.map = null;
    };
  }, [map, userPosition]);

  useEffect(() => {
    if (!map || !userPosition || selected) return;
    map.setCenter(userPosition);
    map.setZoom(NEARBY_ZOOM);
    // Only when the position is found: choosing a train and coming back must not move the map.
  }, [map, userPosition]);

  if (!mapsKey) {
    return (
      <MapMessage title="Add your Google Maps key">
        Copy <code>.env.example</code> to <code>.env.local</code>, paste your key there, then restart{' '}
        <code>npm run dev</code>.
      </MapMessage>
    );
  }
  if (failed) {
    return <MapMessage title="The map didn't load">Check your connection and reload the page.</MapMessage>;
  }
  return <div ref={container} className="map" />;
}

function MapMessage({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className="map map-message">
      <h2>{title}</h2>
      <p>{children}</p>
    </div>
  );
}
