import { trainIconSvg } from './trainIcon';
import type { TrainType } from './trainTypes';

export function TrainIcon({ type }: { type: TrainType }) {
  return <span className="icon-slot" dangerouslySetInnerHTML={{ __html: trainIconSvg(type) }} />;
}
