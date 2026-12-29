import { TRAIN_TYPES, type Face, type TrainType, type TrainTypeStyle } from './trainTypes';

const GLASS = '#1c2733';
const LAMP = '#fff3b0';
const lamps = (y: number) => `<circle cx="12.5" cy="${y}" r="2" fill="${LAMP}"/><circle cx="31.5" cy="${y}" r="2" fill="${LAMP}"/>`;

const FACES: Record<Face, (style: TrainTypeStyle) => string> = {
  streamlined: ({ body, band }) => `
    <path class="shell" d="M7 38V19Q7 2 22 2t15 17v19z" fill="${body}"/>
    <path d="M7 27q15 6 30 0v11H7z" fill="${band}"/>
    <path d="M11.5 20Q11.5 6.5 22 6.5T32.5 20L30 24.5H14z" fill="${GLASS}"/>
    ${lamps(32)}`,
  electric: ({ body, band }) => `
    <path d="M14 7l8-5.5L30 7" fill="none" stroke="#161616" stroke-width="2"/>
    <rect class="shell" x="6" y="6" width="32" height="32" rx="5" fill="${body}"/>
    <path d="M6 22h32v7H6z" fill="${band}"/>
    <rect x="10" y="10.5" width="10.5" height="9" rx="1.5" fill="${GLASS}"/>
    <rect x="23.5" y="10.5" width="10.5" height="9" rx="1.5" fill="${GLASS}"/>
    ${lamps(32.5)}`,
  multipleUnit: ({ body, band }) => `
    <rect class="shell" x="6" y="3" width="32" height="35" rx="3" fill="${body}"/>
    <path d="M6 21h32v8H6z" fill="${band}"/>
    <rect x="9" y="8" width="7.5" height="10" fill="${GLASS}"/>
    <rect x="27.5" y="8" width="7.5" height="10" fill="${GLASS}"/>
    <rect x="18" y="7" width="8" height="28" fill="${body}" stroke="${GLASS}" stroke-width="1.5"/>
    <rect x="20" y="9.5" width="4" height="7" fill="${GLASS}"/>
    ${lamps(32.5)}`,
  diesel: ({ body, band }) => `
    <rect class="shell" x="6" y="5" width="32" height="33" rx="3" fill="${body}"/>
    <rect x="8.5" y="9" width="7" height="8" fill="${GLASS}"/>
    <rect x="28.5" y="9" width="7" height="8" fill="${GLASS}"/>
    <path d="M17 38V11q0-3 3-3h4q3 0 3 3v27z" fill="${band}" stroke="${GLASS}" stroke-width="1.5"/>
    <path d="M19.5 18h5m-5 4h5m-5 4h5m-5 4h5" stroke="${GLASS}" stroke-width="1.75"/>
    <circle cx="22" cy="12.5" r="2.25" fill="${LAMP}"/>
    <path d="M6 24h11v4H6zM27 24h11v4H27z" fill="${band}"/>`,
  doubleDecker: ({ body, band }) => `
    <rect class="shell" x="7" y="1" width="30" height="37" rx="5" fill="${body}"/>
    <path d="M7 16h30v5H7z" fill="${band}"/>
    <rect x="11" y="5.5" width="22" height="8" rx="1.5" fill="${GLASS}"/>
    <rect x="11" y="23.5" width="22" height="7" rx="1.5" fill="${GLASS}"/>
    ${lamps(34)}`,
  steam: ({ body, band }) => `
    <path class="shell" d="M17 1h10l-1.5 8A14.5 14.5 0 0 1 34 32v6H10v-6A14.5 14.5 0 0 1 18.5 9z" fill="${body}"/>
    <circle cx="22" cy="22" r="10.5" fill="none" stroke="${band}" stroke-width="2.5"/>
    <circle cx="22" cy="22" r="3.5" fill="${LAMP}"/>
    <path d="M10 34h24v4H10z" fill="${band}"/>`,
};

const images = new Map<TrainType, HTMLImageElement>();

/** The icon as a picture for drawing on a canvas, or null until the browser has it ready. */
export function trainIconImage(type: TrainType): HTMLImageElement | null {
  let image = images.get(type);
  if (!image) {
    image = new Image();
    // On its own, a picture has neither the page's styles nor its font, and needs a size and a namespace.
    const style = '<style>.shell{stroke:#161616;stroke-width:1.5}text{font:700 13px system-ui,sans-serif}</style>';
    const svg = trainIconSvg(type)
      .replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" width="132" height="156" ')
      .replace('>', `>${style}`);
    image.src = `data:image/svg+xml,${encodeURIComponent(svg)}`;
    images.set(type, image);
  }
  return image.complete && image.naturalWidth > 0 ? image : null;
}

/** The icon as SVG markup. Built only from the fixed table above, so it is safe to insert as HTML. */
export function trainIconSvg(type: TrainType): string {
  const style = TRAIN_TYPES[type] ?? TRAIN_TYPES.OTHER;
  return `<svg class="train-icon" viewBox="0 0 44 52" aria-hidden="true">
    ${FACES[style.face](style)}
    <rect x="7" y="36" width="30" height="15" rx="4" fill="#161616" stroke="#ffffff" stroke-width="1.5"/>
    <text x="22" y="47.75" text-anchor="middle" fill="#ffffff">${style.code}</text>
  </svg>`;
}
