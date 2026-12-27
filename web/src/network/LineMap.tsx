import { useEffect, useRef } from 'react';
import type { Line, Report } from '../shared/api';

/** A flagged or unbacked report must not make a station look troubled. */
function mood(reports: Report[]) {
  if (reports.some((report) => report.status === 'VERIFIED')) return 'confirmed';
  if (reports.some((report) => !report.suspicious)) return 'reported';
  return '';
}

const LABEL = { confirmed: ', confirmed problem', reported: ', unconfirmed report', '': '' };

type Props = { line: Line; stationId: string; reports: Report[]; mayStop: string[]; onPick: (id: string) => void };

export function LineMap({ line, stationId, reports, mayStop, onPick }: Props) {
  const strip = useRef<HTMLUListElement>(null);
  const confirmed = new Set(reports.filter((report) => report.status === 'VERIFIED').map((report) => report.stationId)).size;

  useEffect(() => {
    const list = strip.current;
    const current = list?.querySelector<HTMLElement>('[aria-current]');
    if (list && current) list.scrollLeft = current.offsetLeft - list.clientWidth / 2 + current.clientWidth / 2;
  }, [stationId, line.id]);

  return (
    <section className="map" style={{ '--line': line.color } as React.CSSProperties} aria-label={`${line.name} line`}>
      <p className="map-head">
        <b>{line.name} line</b>
        <span>{confirmed === 0 ? 'No confirmed problems' : `Confirmed problems at ${confirmed} ${confirmed === 1 ? 'station' : 'stations'}`}</span>
      </p>
      <ul ref={strip}>
        {line.stations.map((station) => {
          const state = mood(reports.filter((report) => report.stationId === station.id));
          return (
            <li key={station.id} className={mayStop.includes(station.id) ? 'wet' : undefined} aria-current={station.id === stationId || undefined}>
              <button className={state} onClick={() => onPick(station.id)} aria-label={station.name + LABEL[state] + (mayStop.includes(station.id) ? ', trains may stop here because of water' : '')}>
                <i />
                <span>{station.name}</span>
              </button>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
