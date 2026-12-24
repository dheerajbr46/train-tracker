import type { PositionUpdate, TrainDetails } from '../api/trains';
import { trainIconSvg } from '../icons/iconSvg';
import { TrainMotion } from '../tracking/trainMotion';
import { RouteLine } from './routeLine';
import { StationLabels } from './stationLabels';
import { TrackFlow } from './trackFlow';
import { TrainCard } from './trainCard';

const COVERED_LINE_REFRESH_MS = 250;
/** A share of the route rather than a distance, so the light can be seen when the whole route is in view. */
const FLOW_SHARE_OF_ROUTE = 0.25;
const ROUTE_PADDING = 72;

/** One train with its route and stations, moved smoothly on every frame. */
export class SelectedTrainLayer {
  following = false;

  private readonly line: RouteLine;
  private readonly motion = new TrainMotion();
  private readonly shapes: google.maps.Polyline[];
  private readonly covered: google.maps.Polyline;
  private readonly flow: TrackFlow;
  private readonly stations: StationLabels;
  private readonly train: google.maps.marker.AdvancedMarkerElement;
  private readonly content = document.createElement('div');
  private readonly heading: HTMLElement;
  private readonly card: TrainCard;
  private latest: PositionUpdate | null = null;
  private shownKm = 0;
  private coveredDrawnAt = 0;
  private frame: number;

  constructor(
    private readonly map: google.maps.Map,
    private readonly details: TrainDetails,
  ) {
    const { path, stops, type, name } = details;
    this.line = new RouteLine(path);
    this.shapes = [
      new google.maps.Polyline({ map, path, strokeColor: '#ffffff', strokeWeight: 9, zIndex: 1 }),
      new google.maps.Polyline({ map, path, strokeColor: '#8a94a0', strokeWeight: 5, zIndex: 2 }),
    ];
    this.covered = new google.maps.Polyline({ map, path: [], strokeColor: '#1257c9', strokeWeight: 5, zIndex: 3 });
    this.flow = new TrackFlow(map);
    this.stations = new StationLabels(map, stops, this.line);

    this.content.className = 'train-marker';
    this.content.innerHTML = `<i class="heading"></i>${trainIconSvg(type)}`;
    this.heading = this.content.querySelector<HTMLElement>('.heading')!;
    this.train = new google.maps.marker.AdvancedMarkerElement({ content: this.content, title: name, zIndex: 10, gmpClickable: true });
    this.card = new TrainCard(this.content, map.getDiv(), details);
    this.content.append(this.card.element);
    this.train.addEventListener('gmp-click', () => this.card.toggle(this.latest, this.line.headingAt(this.shownKm)));

    const bounds = new google.maps.LatLngBounds();
    path.forEach((point) => bounds.extend(point));
    map.fitBounds(bounds, ROUTE_PADDING);

    this.frame = requestAnimationFrame(this.animate);
  }

  update(update: PositionUpdate): void {
    this.motion.update(update, this.details.stops[update.nextStopIndex]!.km, performance.now());
    this.content.dataset.quality = update.quality;
    this.stations.update(update);
    this.latest = update;
    // Without a recent report we can't claim the train is moving.
    this.flow.setSpeed(update.status === 'RUNNING' && update.quality !== 'STALE' ? update.speedKmph : 0);
    this.card.update(update, this.line.headingAt(this.shownKm));
  }

  pin(stationCode: string | null): void {
    this.stations.pin(stationCode);
  }

  destroy(): void {
    cancelAnimationFrame(this.frame);
    [...this.shapes, this.covered].forEach((shape) => shape.setMap(null));
    this.flow.destroy();
    this.stations.destroy();
    this.train.map = null;
  }

  private readonly animate = (now: number): void => {
    const km = this.motion.kmAt(now);
    if (km !== null) {
      this.shownKm = km;
      const position = this.line.pointAt(km);
      this.train.position = position;
      this.heading.style.rotate = `${this.line.headingAt(km)}deg`;
      if (!this.train.map) this.train.map = this.map;
      if (now - this.coveredDrawnAt > COVERED_LINE_REFRESH_MS) {
        this.covered.setPath(this.line.pathUpTo(km));
        this.flow.setPath(this.line.pathBetween(km, km + this.line.lengthKm * FLOW_SHARE_OF_ROUTE));
        this.coveredDrawnAt = now;
      }
      this.flow.animate(now);
      if (this.following) this.map.moveCamera({ center: position });
    }
    this.frame = requestAnimationFrame(this.animate);
  };
}
