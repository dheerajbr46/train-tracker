import type { LatLng, MapTrain } from '../api/trains';
import { trainIconSvg } from '../icons/iconSvg';
import { TrainCanvas } from './trainCanvas';

/** Further than any train moves between updates, so it should jump rather than slide. */
const JUMP_DEGREES = 0.5;
/** Up to this many trains are shown as detailed icons, and more as small arrows. */
const DETAILED = 45;
/** With a crowded map, moving trains less often keeps scrolling smooth. */
const CROWDED_FRAME_MS = 80;

interface Item {
  train: MapTrain;
  from: LatLng;
  to: LatLng;
  icon?: { marker: google.maps.marker.AdvancedMarkerElement; heading: HTMLElement };
}

const between = (from: LatLng, to: LatLng, fraction: number): LatLng => ({
  lat: from.lat + (to.lat - from.lat) * fraction,
  lng: from.lng + (to.lng - from.lng) * fraction,
});

/** Many trains at once. Each slides from its previous position to its latest one. */
export class MapTrainsLayer {
  private readonly items = new Map<string, Item>();
  private readonly canvas: TrainCanvas;
  private updatedAt = 0;
  private updateEveryMs = 1;
  private lastFrame = 0;
  private detailed = false;
  private frame: number;

  constructor(private readonly map: google.maps.Map, private readonly onSelect: (number: string) => void) {
    this.canvas = new TrainCanvas(map, onSelect);
    this.frame = requestAnimationFrame(this.animate);
  }

  /** @param nextUpdateMs when the next positions are expected, which is how long the slide takes */
  show(trains: MapTrain[], nextUpdateMs: number): void {
    const progress = this.progress(performance.now());
    this.detailed = trains.length <= DETAILED;
    const current = new Set(trains.map((train) => train.number));
    for (const [number, item] of this.items) {
      if (!current.has(number)) {
        removeIcon(item);
        this.items.delete(number);
      }
    }
    for (const train of trains) {
      const item = this.items.get(train.number) ?? { train, from: train.location, to: train.location };
      const shown = between(item.from, item.to, progress);
      const far =
        Math.abs(shown.lat - train.location.lat) > JUMP_DEGREES || Math.abs(shown.lng - train.location.lng) > JUMP_DEGREES;
      item.train = train;
      item.from = far ? train.location : shown;
      item.to = train.location;
      if (this.detailed) {
        item.icon ??= this.createIcon(train);
        item.icon.heading.style.rotate = `${train.heading}deg`;
      } else {
        removeIcon(item);
      }
      this.items.set(train.number, item);
    }
    this.updateEveryMs = nextUpdateMs;
    this.updatedAt = performance.now();
    this.lastFrame = 0;
  }

  destroy(): void {
    cancelAnimationFrame(this.frame);
    this.items.forEach(removeIcon);
    this.items.clear();
    this.canvas.destroy();
  }

  private createIcon(train: MapTrain): NonNullable<Item['icon']> {
    const content = document.createElement('div');
    content.className = 'train-marker small';
    content.innerHTML = `<i class="heading"></i>${trainIconSvg(train.type)}`;
    const marker = new google.maps.marker.AdvancedMarkerElement({
      map: this.map,
      position: train.location,
      content,
      title: `${train.name} (${train.number})`,
      gmpClickable: true,
    });
    marker.addEventListener('gmp-click', () => this.onSelect(train.number));
    return { marker, heading: content.querySelector<HTMLElement>('.heading')! };
  }

  private progress(now: number): number {
    return Math.min(1, (now - this.updatedAt) / this.updateEveryMs);
  }

  private readonly animate = (now: number): void => {
    if (this.detailed || now - this.lastFrame >= CROWDED_FRAME_MS) {
      this.lastFrame = now;
      const progress = this.progress(now);
      if (this.detailed) {
        for (const { icon, from, to } of this.items.values()) {
          if (icon && from !== to) icon.marker.position = between(from, to, progress);
        }
        this.canvas.draw([]);
      } else {
        this.canvas.draw([...this.items.values()].map(({ train, from, to }) => ({ ...train, location: between(from, to, progress) })));
      }
    }
    this.frame = requestAnimationFrame(this.animate);
  };
}

function removeIcon(item: Item): void {
  if (item.icon) item.icon.marker.map = null;
  delete item.icon;
}
