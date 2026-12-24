/** Close enough that a real train visibly moves: about 2 pixels a second at 70 km/h. */
const REAL_TIME_ZOOM = 14;
/** Demo trains can run many times faster, and would race across a close-up map. */
const FASTEST_ZOOM = 11;

/** The zoom for following a train. Each step out halves its speed on screen, making up for a faster clock. */
export function followZoom(clockRate: number): number {
  return Math.max(FASTEST_ZOOM, Math.round(REAL_TIME_ZOOM - Math.log2(Math.max(1, clockRate))));
}
