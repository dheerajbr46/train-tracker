import { useEffect, useState } from 'react';
import type { ReplayPlayer } from '../explore/replayPlayer';
import { clockTime } from '../tracking/format';

const MINUTE = 60_000;
const dayFormat = new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'Asia/Kolkata' });

/** Controls for the replay, shown on the map. */
export function ReplayBar({ player, onClose }: { player: ReplayPlayer; onClose: () => void }) {
  const [shown, setShown] = useState({ time: player.time, playing: player.playing, trains: 0 });

  useEffect(
    () =>
      player.onTick(() =>
        setShown((before) => {
          // The clock jumps minutes per frame. Five times a second is as fast as anyone can read.
          const time = Math.round(player.time / (5 * MINUTE)) * 5 * MINUTE;
          if (before.time === time && before.playing === player.playing) return before;
          return { time, playing: player.playing, trains: player.trains().length };
        }),
      ),
    [player],
  );

  return (
    <section className="replay-bar" aria-label="Replay">
      <button className="replay-play" onClick={() => player.toggle()} aria-label={shown.playing ? 'Pause' : 'Play'}>
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d={shown.playing ? 'M7 5h3.5v14H7zM13.5 5H17v14h-3.5z' : 'M8 5l11 7-11 7z'} />
        </svg>
      </button>
      <div className="replay-time">
        <p>
          <strong>{clockTime(shown.time)}</strong> {dayFormat.format(shown.time)}
          <span>{shown.trains.toLocaleString('en-IN')} trains</span>
        </p>
        <input
          type="range"
          aria-label="Time"
          aria-valuetext={`${clockTime(shown.time)}, ${dayFormat.format(shown.time)}`}
          min={player.frames.start}
          max={player.frames.end}
          step={5 * MINUTE}
          value={shown.time}
          onChange={(event) => player.seek(Number(event.target.value))}
        />
      </div>
      <button className="replay-close" onClick={onClose}>Close</button>
    </section>
  );
}
