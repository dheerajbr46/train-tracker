import type { PositionUpdate, TrainDetails } from '../api/trains';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { trainFacts } from '../tracking/trainFacts';
import { fitPlacement, LABEL_GAP, rankPlacements, visibleMap, type Placement } from './labelPlacement';

/** A small card about the train. It sits inside the train's marker, so it travels with it. */
export class TrainCard {
  readonly element = document.createElement('div');

  private readonly movement = document.createElement('span');
  private readonly delay = document.createElement('span');
  private readonly trust = document.createElement('small');

  constructor(
    private readonly marker: HTMLElement,
    private readonly mapDiv: HTMLElement,
    private readonly details: TrainDetails,
  ) {
    const name = document.createElement('strong');
    name.textContent = details.name;
    const about = document.createElement('small');
    about.textContent = `${details.number}, ${TRAIN_TYPES[details.type].label}`;
    const route = document.createElement('small');
    route.textContent = `${details.stops[0]!.name} to ${details.stops.at(-1)!.name}`;
    const facts = document.createElement('p');
    facts.append(this.movement, this.delay);

    this.element.className = 'train-card';
    this.element.style.setProperty('--gap', `${LABEL_GAP}px`);
    this.element.append(name, about, route, facts, this.trust);
    this.element.hidden = true;
  }

  toggle(update: PositionUpdate | null, heading: number): void {
    this.element.hidden = !this.element.hidden;
    if (update) this.update(update, heading);
  }

  update(update: PositionUpdate, heading: number): void {
    if (this.element.hidden) return;
    const { movement, delay, trust } = trainFacts(this.details.stops, update);
    this.movement.textContent = movement;
    this.delay.textContent = delay.text;
    this.delay.className = delay.late ? 'delay late' : 'delay';
    this.trust.textContent = trust ?? '';
    this.trust.hidden = trust === null;

    const train = this.marker.getBoundingClientRect();
    this.element.dataset.placement = fitPlacement(
      rankPlacements([heading, heading + 180]),
      { x: train.left + train.width / 2, y: train.top + train.height / 2 },
      { width: this.element.offsetWidth, height: this.element.offsetHeight },
      visibleMap(this.mapDiv),
      this.element.dataset.placement as Placement | undefined,
    );
  }
}
