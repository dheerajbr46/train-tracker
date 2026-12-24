import { importLibrary, setOptions } from '@googlemaps/js-api-loader';

export const mapsKey: string = import.meta.env.VITE_GOOGLE_MAPS_API_KEY ?? '';
export const mapId: string = import.meta.env.VITE_GOOGLE_MAPS_MAP_ID || 'DEMO_MAP_ID';

let loading: Promise<void> | null = null;

/** Loads Google Maps once, however many components ask for it. */
export function loadGoogleMaps(): Promise<void> {
  if (!loading) {
    setOptions({ key: mapsKey, v: 'weekly', region: 'IN', language: 'en' });
    loading = Promise.all([importLibrary('maps'), importLibrary('marker')]).then(() => undefined);
  }
  return loading;
}
