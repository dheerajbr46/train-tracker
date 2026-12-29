import { useRef, useState, type PointerEvent, type ReactNode } from 'react';

/** How much of the screen the sheet takes on a phone. On a wide screen it's a normal side panel. */
export type SheetSize = 'small' | 'half' | 'full';
const HEIGHTS: Record<SheetSize, number> = { small: 0.17, half: 0.46, full: 0.88 };
const SIZES = Object.keys(HEIGHTS) as SheetSize[];
const FLICK_PX_PER_MS = 0.5;
const TAP_PX = 6;

interface Props {
  label: string;
  size: SheetSize;
  onSize: (size: SheetSize) => void;
  children: ReactNode;
}

/** The panel. On a phone it can be dragged up for more to read, or down for more map. */
export function Sheet({ label, size, onSize, children }: Props) {
  const drag = useRef<{ startY: number; startHeight: number; lastY: number; lastAt: number; speed: number } | null>(null);
  /** The browser reports a click after a drag too, which must not count as a tap. */
  const dragged = useRef(false);
  const [height, setHeight] = useState<number | null>(null);

  function onPointerDown(event: PointerEvent) {
    event.currentTarget.setPointerCapture(event.pointerId);
    dragged.current = false;
    const startHeight = event.currentTarget.parentElement!.clientHeight;
    drag.current = { startY: event.clientY, startHeight, lastY: event.clientY, lastAt: event.timeStamp, speed: 0 };
  }

  function onPointerMove(event: PointerEvent) {
    const current = drag.current;
    if (!current || (!dragged.current && Math.abs(event.clientY - current.startY) < TAP_PX)) return;
    dragged.current = true;
    current.speed = (current.lastY - event.clientY) / Math.max(1, event.timeStamp - current.lastAt);
    current.lastY = event.clientY;
    current.lastAt = event.timeStamp;
    setHeight(Math.min(window.innerHeight * 0.92, Math.max(80, current.startHeight + current.startY - event.clientY)));
  }

  function onPointerUp() {
    const current = drag.current;
    drag.current = null;
    if (!current || height === null) return;
    const share = height / window.innerHeight;
    if (Math.abs(current.speed) > FLICK_PX_PER_MS) {
      const next = SIZES.indexOf(size) + Math.sign(current.speed);
      onSize(SIZES[Math.min(SIZES.length - 1, Math.max(0, next))]!);
    } else {
      onSize(SIZES.reduce((best, one) => (Math.abs(HEIGHTS[one] - share) < Math.abs(HEIGHTS[best] - share) ? one : best)));
    }
    setHeight(null);
  }

  return (
    <aside className="sheet" data-size={size} data-dragging={height !== null} aria-label={label} style={height === null ? undefined : { height }}>
      <button
        className="sheet-handle"
        aria-label={size === 'full' ? 'Show more map' : 'Show more details'}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerUp}
        onPointerCancel={onPointerUp}
        onClick={() => {
          if (!dragged.current) onSize(size === 'half' ? 'full' : 'half');
          dragged.current = false;
        }}
      />
      <div className="panel">{children}</div>
    </aside>
  );
}
