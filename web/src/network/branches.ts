import type { Line, Station } from '../shared/api';

/** A train can run between two stations unless they are on different branches. */
export const sameRoute = (a: Station, b: Station) => !a.branch || !b.branch || a.branch === b.branch;

/** The shared stretch first, then each branch with the name of its last station. */
export function stretches(line: Line) {
  const ids = [...new Set(line.stations.map((station) => station.branch))];
  return ids.map((id) => {
    const stations = line.stations.filter((station) => station.branch === id);
    return { id, stations, end: stations.at(-1)!.name };
  });
}
