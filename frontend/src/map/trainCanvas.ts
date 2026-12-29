import type { LatLng } from '../api/trains';
import { groupOf } from '../icons/trainGroups';
import { trainIconImage } from '../icons/iconSvg';
import type { TrainType } from '../icons/trainTypes';
import { toWorld } from './mercator';

export interface CanvasTrain {
  number: string;
  name: string;
  type: TrainType;
  location: LatLng;
  heading: number;
  /** Where it was a little earlier, newest first. Drawn as a fading tail. */
  tail?: LatLng[];
}

/** How far from a train a click still counts, in pixels. Fingers need more room than a mouse. */
const REACH = window.matchMedia('(pointer: coarse)').matches ? 24 : 14;
const TAIL_OPACITY = [0.75, 0.45, 0.2];
/** From about the size of a state on screen, there's room for each train's own icon instead of an arrow. */
const ICONS_FROM_ZOOM = 6.5;
const REFERENCE = { lat: 0, lng: 80 };

/**
 * Draws any number of trains as small arrows on one canvas, which stays smooth where thousands of markers
 * would not. The canvas itself ignores the mouse, so the map still pans and zooms; clicks are matched to the
 * nearest train.
 */
export class TrainCanvas {
  private readonly overlay = new google.maps.OverlayView();
  private readonly canvas = document.createElement('canvas');
  private readonly tip = document.createElement('div');
  private readonly listeners: google.maps.MapsEventListener[];
  private trains: CanvasTrain[] = [];
  private points: { x: number; y: number }[] = [];
  private hovered: string | null = null;

  constructor(private readonly map: google.maps.Map, onSelect: (number: string) => void) {
    this.canvas.style.position = 'absolute';
    this.canvas.style.pointerEvents = 'none';
    this.tip.className = 'map-tip';
    this.tip.hidden = true;
    map.getDiv().append(this.tip);
    this.overlay.onAdd = () => this.overlay.getPanes()?.overlayLayer.append(this.canvas);
    this.overlay.onRemove = () => this.canvas.remove();
    this.overlay.draw = () => this.draw(this.trains);
    this.overlay.setMap(map);
    this.listeners = [
      map.addListener('click', (event: google.maps.MapMouseEvent) => {
        const train = this.nearest(event);
        if (train) onSelect(train.number);
      }),
      map.addListener('mousemove', (event: google.maps.MapMouseEvent) => this.hover(this.nearest(event))),
      map.addListener('mouseout', () => this.hover(null)),
    ];
  }

  destroy(): void {
    this.listeners.forEach((listener) => listener.remove());
    this.hover(null);
    this.tip.remove();
    this.overlay.setMap(null);
  }

  draw(trains: CanvasTrain[]): void {
    this.trains = trains;
    const projection = this.overlay.getProjection();
    const corner = projection?.fromContainerPixelToLatLng(new google.maps.Point(0, 0));
    const origin = corner && projection.fromLatLngToDivPixel(corner);
    const reference = projection?.fromLatLngToDivPixel(new google.maps.LatLng(REFERENCE));
    const context = this.canvas.getContext('2d');
    if (!origin || !reference || !context) return;

    const { clientWidth: width, clientHeight: height } = this.map.getDiv();
    const scale = window.devicePixelRatio;
    if (this.canvas.width !== Math.round(width * scale) || this.canvas.height !== Math.round(height * scale)) {
      this.canvas.width = Math.round(width * scale);
      this.canvas.height = Math.round(height * scale);
      this.canvas.style.width = `${width}px`;
      this.canvas.style.height = `${height}px`;
    }
    this.canvas.style.left = `${origin.x}px`;
    this.canvas.style.top = `${origin.y}px`;
    context.setTransform(scale, 0, 0, scale, 0, 0);
    context.clearRect(0, 0, width, height);

    // One projection for all: with no tilt or rotation, the map is just a scaled and shifted world.
    const zoom = this.map.getZoom() ?? 5;
    const world = 256 * 2 ** zoom;
    const zero = toWorld(REFERENCE);
    const place = (location: LatLng) => {
      const { x, y } = toWorld(location);
      return { x: (x - zero.x) * world + reference.x - origin.x, y: (y - zero.y) * world + reference.y - origin.y };
    };
    const size = Math.min(9, Math.max(4.5, zoom + 0.2));
    this.points = trains.map((train) => place(train.location));

    context.lineCap = 'round';
    context.lineWidth = size * 0.45;
    trains.forEach((train, index) => {
      if (!train.tail) return;
      context.strokeStyle = groupOf(train.type).color;
      let from = this.points[index]!;
      train.tail.forEach((location, step) => {
        const to = place(location);
        context.globalAlpha = TAIL_OPACITY[step] ?? 0;
        context.beginPath();
        context.moveTo(from.x, from.y);
        context.lineTo(to.x, to.y);
        context.stroke();
        from = to;
      });
    });
    context.globalAlpha = 1;

    // Backwards, so the best-known trains, which come first, end up on top.
    for (let index = trains.length - 1; index >= 0; index--) {
      const train = trains[index]!;
      const { x, y } = this.points[index]!;
      if (x < -20 || y < -20 || x > width + 20 || y > height + 20) continue;
      const icon = zoom >= ICONS_FROM_ZOOM ? trainIconImage(train.type) : null;
      const larger = train.number === this.hovered ? 1.4 : 1;
      if (icon) drawIcon(context, icon, train, x, y, larger);
      else drawTrain(context, train, x, y, size * larger);
    }
    if (this.hovered) this.placeTip();
  }

  private nearest(event: google.maps.MapMouseEvent): CanvasTrain | null {
    const pixel = event.latLng && this.overlay.getProjection()?.fromLatLngToContainerPixel(event.latLng);
    if (!pixel) return null;
    let best: CanvasTrain | null = null;
    let reach = REACH;
    this.points.forEach((point, index) => {
      const away = Math.hypot(point.x - pixel.x, point.y - pixel.y);
      if (away <= reach) {
        reach = away;
        best = this.trains[index]!;
      }
    });
    return best;
  }

  private hover(train: CanvasTrain | null): void {
    if (this.hovered === (train?.number ?? null)) return;
    this.hovered = train?.number ?? null;
    this.map.setOptions({ draggableCursor: train ? 'pointer' : null });
    this.tip.hidden = !train;
    if (train) this.tip.textContent = `${train.name}, ${train.number}`;
    this.draw(this.trains);
  }

  private placeTip(): void {
    const point = this.points[this.trains.findIndex((train) => train.number === this.hovered)];
    this.tip.hidden = !point;
    if (point) this.tip.style.translate = `${point.x}px ${point.y}px`;
  }
}

/** The same icon and pointer as when few trains are shown. */
function drawIcon(context: CanvasRenderingContext2D, icon: HTMLImageElement, train: CanvasTrain, x: number, y: number, scale: number): void {
  context.save();
  context.translate(x, y);
  context.scale(scale, scale);
  context.save();
  context.rotate((train.heading * Math.PI) / 180);
  context.beginPath();
  context.moveTo(0, -25);
  context.lineTo(5, -14);
  context.lineTo(-5, -14);
  context.closePath();
  context.lineJoin = 'round';
  context.lineWidth = 3;
  context.strokeStyle = '#161616';
  context.stroke();
  context.fillStyle = '#f7c600';
  context.fill();
  context.restore();
  context.drawImage(icon, -11, -13, 22, 26);
  context.restore();
}

/** An arrow pointing the way the train goes. Locals are round, as they turn back and forth all day. */
function drawTrain(context: CanvasRenderingContext2D, train: CanvasTrain, x: number, y: number, size: number): void {
  const group = groupOf(train.type);
  context.save();
  context.translate(x, y);
  context.beginPath();
  if (group.id === 'local') {
    context.arc(0, 0, size * 0.75, 0, 2 * Math.PI);
  } else {
    context.rotate((train.heading * Math.PI) / 180);
    context.moveTo(0, -size * 1.35);
    context.lineTo(size * 0.95, size);
    context.lineTo(0, size * 0.5);
    context.lineTo(-size * 0.95, size);
    context.closePath();
  }
  context.lineJoin = 'round';
  context.lineWidth = Math.max(1.5, size * 0.35);
  context.strokeStyle = '#ffffff';
  context.stroke();
  context.fillStyle = group.color;
  context.fill();
  context.restore();
}
