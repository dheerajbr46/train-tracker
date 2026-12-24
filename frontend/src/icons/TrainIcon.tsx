import { trainIconSvg } from './iconSvg';
import type { TrainType } from './trainTypes';

export function TrainIcon({ type }: { type: TrainType }) {
  return <span className="icon-slot" dangerouslySetInnerHTML={{ __html: trainIconSvg(type) }} />;
}
