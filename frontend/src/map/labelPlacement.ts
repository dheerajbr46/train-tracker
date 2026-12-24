export type Placement = 'above' | 'right' | 'below' | 'left';

export interface Box {
  left: number;
  top: number;
  right: number;
  bottom: number;
}

/** Space between a station and its label. Leaves room for the train icon when it stands there. */
export const LABEL_GAP = 36;

/**
 * Each side of a station: its direction, and how many degrees the track must be away from it for a label
 * there to stay clear. Labels are wide and short, so above and below need more room.
 */
const SIDES: { placement: Placement; bearing: number; clearance: number }[] = [
  { placement: 'above', bearing: 0, clearance: 65 },
  { placement: 'right', bearing: 90, clearance: 35 },
  { placement: 'left', bearing: 270, clearance: 35 },
  { placement: 'below', bearing: 180, clearance: 65 },
];

/** Top of the map, in pixels, that the search box covers. */
const SEARCH_BOX_HEIGHT = 68;
const EDGE_MARGIN = 4;

/** The part of the map where a label can be read. */
export function visibleMap(mapDiv: HTMLElement): Box {
  const { left, top, right, bottom } = mapDiv.getBoundingClientRect();
  return { left: left + EDGE_MARGIN, top: top + SEARCH_BOX_HEIGHT, right: right - EDGE_MARGIN, bottom: bottom - EDGE_MARGIN };
}

const angleBetween = (a: number, b: number) => Math.abs(((a - b + 540) % 360) - 180);

/**
 * Sides for a label, best first: those that won't cover the track (and so the train), then the least bad.
 *
 * @param trackBearings directions in which track leaves the station, in degrees clockwise from north
 */
export function rankPlacements(trackBearings: number[]): Placement[] {
  return SIDES.map(({ placement, bearing, clearance }) => ({
    placement,
    room: Math.min(0, Math.min(...trackBearings.map((track) => angleBetween(track, bearing))) - clearance),
  }))
    .sort((a, b) => b.room - a.room)
    .map(({ placement }) => placement);
}

/**
 * The first side where the whole label is visible. The side in use is kept while it still fits, so the
 * label doesn't jump about as the map moves.
 *
 * @param taken where another label already is
 */
export function fitPlacement(
  ranked: Placement[],
  station: { x: number; y: number },
  label: { width: number; height: number },
  visible: Box,
  inUse?: Placement,
  taken?: Box,
): Placement {
  const fits = (placement: Placement) => {
    const box = labelBox(placement, station, label);
    const inView =
      box.left >= visible.left && box.right <= visible.right && box.top >= visible.top && box.bottom <= visible.bottom;
    return inView && !(taken && overlap(box, taken));
  };
  if (inUse && fits(inUse)) return inUse;
  return ranked.find(fits) ?? ranked[0]!;
}

const overlap = (a: Box, b: Box) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom;

function labelBox(placement: Placement, { x, y }: { x: number; y: number }, { width, height }: { width: number; height: number }): Box {
  const left = { above: x - width / 2, below: x - width / 2, right: x + LABEL_GAP, left: x - LABEL_GAP - width }[placement];
  const top = { above: y - LABEL_GAP - height, below: y + LABEL_GAP, right: y - height / 2, left: y - height / 2 }[placement];
  return { left, top, right: left + width, bottom: top + height };
}
