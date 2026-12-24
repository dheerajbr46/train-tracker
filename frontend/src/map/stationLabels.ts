import type { PositionUpdate, TrainDetails } from '../api/trains';
import { currentStop, stationLabel } from '../tracking/stationLabel';
import { fitPlacement, LABEL_GAP, rankPlacements, visibleMap, type Box, type Placement } from './labelPlacement';
import type { RouteLine } from './routeLine';

/** How far from a station to look when judging which way its track runs. */
const TRACK_SAMPLE_KM = 3;

/**
 * The stations of one train, with a label on the one it is heading for.
 * Tapping another station labels that one too, until it is tapped again or another is chosen.
 */
export class StationLabels {
  private readonly dots: google.maps.marker.AdvancedMarkerElement[];
  private readonly dotElements: HTMLElement[] = [];
  private readonly placements: Placement[][];
  private readonly idle: google.maps.MapsEventListener;
  private readonly current: Label;
  private readonly chosen: Label;
  private chosenIndex: number | null = null;
  private latest: PositionUpdate | null = null;

  constructor(
    private readonly map: google.maps.Map,
    private readonly stops: TrainDetails['stops'],
    line: RouteLine,
  ) {
    this.current = new Label('station-label');
    this.chosen = new Label('station-label chosen');
    this.placements = stops.map(({ km }, index) => {
      const bearings: number[] = [];
      if (index > 0) bearings.push(line.headingAt(km - TRACK_SAMPLE_KM) + 180);
      if (index < stops.length - 1) bearings.push(line.headingAt(km + TRACK_SAMPLE_KM));
      return rankPlacements(bearings);
    });
    this.dots = stops.map((stop, index) => {
      const content = document.createElement('div');
      content.className = 'station-dot';
      this.dotElements.push(content);
      const dot = new google.maps.marker.AdvancedMarkerElement({
        map, position: stop.location, content, title: stop.name, gmpClickable: true,
      });
      dot.addEventListener('gmp-click', () => {
        this.chosenIndex = this.chosenIndex === index ? null : index;
        this.draw();
      });
      return dot;
    });
    // Moving or zooming the map can push a label over its edge.
    this.idle = map.addListener('idle', () => this.draw());
  }

  /** Labels a station that matters to the traveller, such as the one where they board. */
  pin(code: string | null): void {
    const index = this.stops.findIndex((stop) => stop.code === code);
    this.chosenIndex = index < 0 ? null : index;
    this.draw();
  }

  update(update: PositionUpdate): void {
    this.latest = update;
    this.draw();
  }

  destroy(): void {
    this.idle.remove();
    this.dots.forEach((dot) => (dot.map = null));
    this.current.hide();
    this.chosen.hide();
  }

  private draw(): void {
    if (!this.latest) return;
    const current = currentStop(this.latest);
    const taken = this.show(this.current, current, this.chosenIndex === current);
    if (this.chosenIndex === null || this.chosenIndex === current) this.chosen.hide();
    else this.show(this.chosen, this.chosenIndex, true, taken);
  }

  /** @returns where the label ended up */
  private show(label: Label, index: number, chosen: boolean, taken?: Box): Box {
    const stop = this.stops[index]!;
    const { timing, detail } = stationLabel(this.latest!, index, chosen);
    label.show(this.map, stop.location, { name: stop.name, timing, detail });
    return label.place(this.placements[index]!, this.dotElements[index]!, this.map.getDiv(), taken);
  }
}

class Label {
  private readonly content = document.createElement('div');
  private readonly name = document.createElement('strong');
  private readonly timing = document.createElement('span');
  private readonly detail = document.createElement('small');
  private readonly marker: google.maps.marker.AdvancedMarkerElement;
  private station: HTMLElement | null = null;

  constructor(className: string) {
    this.content.className = className;
    this.content.style.setProperty('--gap', `${LABEL_GAP}px`);
    this.content.append(this.name, this.timing, this.detail);
    this.marker = new google.maps.marker.AdvancedMarkerElement({ content: this.content, zIndex: 8 });
  }

  show(map: google.maps.Map, at: google.maps.LatLngLiteral, text: { name: string; timing: string; detail: string | null }): void {
    const { name, timing, detail } = text;
    this.name.textContent = name;
    this.timing.textContent = timing;
    // On narrow labels, break between the platform and the halt, never inside either.
    this.detail.textContent = (detail ?? '').split(' · ').map((part) => part.replaceAll(' ', '\u00a0')).join(' · ');
    this.detail.hidden = detail === null;
    this.marker.position = at;
    if (!this.marker.map) this.marker.map = map;
  }

  place(ranked: Placement[], station: HTMLElement, mapDiv: HTMLElement, taken?: Box): Box {
    const dot = station.getBoundingClientRect();
    const inUse = station === this.station ? (this.content.dataset.placement as Placement | undefined) : undefined;
    this.station = station;
    this.content.dataset.placement = fitPlacement(
      ranked,
      { x: dot.left + dot.width / 2, y: dot.top + dot.height / 2 },
      { width: this.content.offsetWidth, height: this.content.offsetHeight },
      visibleMap(mapDiv),
      inUse,
      taken,
    );
    return this.content.getBoundingClientRect();
  }

  hide(): void {
    this.marker.map = null;
  }
}
