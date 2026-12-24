import type { LatLng, MapTrain } from '../api/trains';
import { trainIconSvg } from '../icons/trainIcon';

/** Further than any train moves between updates, so the marker should jump rather than slide. */
const JUMP_DEGREES = 0.5;
/** With a crowded map, moving markers less often keeps scrolling smooth. */
const CROWDED = 40;
const CROWDED_FRAME_MS = 100;

interface Item {
  marker: google.maps.marker.AdvancedMarkerElement;
  heading: HTMLElement;
  from: LatLng;
  to: LatLng;
}

const between = (from: LatLng, to: LatLng, fraction: number): LatLng => ({
  lat: from.lat + (to.lat - from.lat) * fraction,
  lng: from.lng + (to.lng - from.lng) * fraction,
});

/** Many trains at once. Each slides from its previous position to its latest one. */
export class MapTrainsLayer {
  private readonly items = new Map<string, Item>();
  private updatedAt = 0;
  private lastFrame = 0;
  private frame: number;

  constructor(
    private readonly map: google.maps.Map,
    private readonly updateEveryMs: number,
    private readonly onSelect: (number: string) => void,
  ) {
    this.frame = requestAnimationFrame(this.animate);
  }

  show(trains: MapTrain[]): void {
    const progress = this.progress(performance.now());
    const current = new Set(trains.map((train) => train.number));
    for (const [number, item] of this.items) {
      if (!current.has(number)) {
        item.marker.map = null;
        this.items.delete(number);
      }
    }
    for (const train of trains) {
      const item = this.items.get(train.number);
      if (item) {
        const shown = between(item.from, item.to, progress);
        const far =
          Math.abs(shown.lat - train.location.lat) > JUMP_DEGREES || Math.abs(shown.lng - train.location.lng) > JUMP_DEGREES;
        item.from = far ? train.location : shown;
        item.to = train.location;
        item.heading.style.rotate = `${train.heading}deg`;
      } else {
        this.items.set(train.number, this.create(train));
      }
    }
    this.updatedAt = performance.now();
  }

  destroy(): void {
    cancelAnimationFrame(this.frame);
    this.items.forEach((item) => (item.marker.map = null));
    this.items.clear();
  }

  private create(train: MapTrain): Item {
    const content = document.createElement('div');
    content.className = 'train-marker small';
    content.innerHTML = `<i class="heading"></i>${trainIconSvg(train.type)}`;
    const heading = content.querySelector<HTMLElement>('.heading')!;
    heading.style.rotate = `${train.heading}deg`;
    const marker = new google.maps.marker.AdvancedMarkerElement({
      map: this.map,
      position: train.location,
      content,
      title: `${train.name} (${train.number})`,
      gmpClickable: true,
    });
    marker.addEventListener('gmp-click', () => this.onSelect(train.number));
    return { marker, heading, from: train.location, to: train.location };
  }

  private progress(now: number): number {
    return Math.min(1, (now - this.updatedAt) / this.updateEveryMs);
  }

  private readonly animate = (now: number): void => {
    if (this.items.size <= CROWDED || now - this.lastFrame >= CROWDED_FRAME_MS) {
      this.lastFrame = now;
      const progress = this.progress(now);
      for (const { marker, from, to } of this.items.values()) {
        if (from !== to) marker.position = between(from, to, progress);
      }
    }
    this.frame = requestAnimationFrame(this.animate);
  };
}
