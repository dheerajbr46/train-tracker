import { useCallback, useEffect, useState } from 'react';
import type { LatLng } from '../api/trains';

export type LocationState =
  | { status: 'unknown' | 'asking' | 'blocked' | 'unavailable'; position: null }
  | { status: 'found'; position: LatLng };

/**
 * The visitor's position, which never leaves the browser.
 * The browser only asks for permission when `locate` is called, or not at all if it was granted before.
 */
export function useLocation(): { location: LocationState; locate: () => void } {
  const [location, setLocation] = useState<LocationState>({ status: 'unknown', position: null });

  const locate = useCallback(() => {
    if (!('geolocation' in navigator)) {
      setLocation({ status: 'unavailable', position: null });
      return;
    }
    setLocation({ status: 'asking', position: null });
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => setLocation({ status: 'found', position: { lat: coords.latitude, lng: coords.longitude } }),
      (error) =>
        setLocation({ status: error.code === error.PERMISSION_DENIED ? 'blocked' : 'unavailable', position: null }),
      { timeout: 10_000, maximumAge: 5 * 60_000 },
    );
  }, []);

  useEffect(() => {
    navigator.permissions
      ?.query({ name: 'geolocation' })
      .then((permission) => {
        if (permission.state === 'granted') locate();
      })
      .catch(() => {}); // Some browsers can't tell us. The button still works.
  }, [locate]);

  return { location, locate };
}
