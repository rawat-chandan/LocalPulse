import type { Line, Station } from '../shared/api';
import { stretches } from './branches';

type Props = { line: Line; only?: (station: Station) => boolean };

/** The options of a station list, grouped by branch where a line has any. */
export function StationOptions({ line, only = () => true }: Props) {
  const options = (stations: Station[]) =>
    stations.filter(only).map((station) => <option key={station.id} value={station.id}>{station.name}</option>);
  return stretches(line).map(({ id, stations, end }) => (id && stations.some(only)
    ? <optgroup key={id} label={`Towards ${end}`}>{options(stations)}</optgroup>
    : options(stations)));
}
