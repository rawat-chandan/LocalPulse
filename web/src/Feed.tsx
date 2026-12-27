import type { Report, Stance, Station } from './api';
import { STATUS, ago, title } from './text';

type Props = {
  reports: Report[] | null;
  stations: Station[];
  onReport: () => void;
  onVote: (id: string, stance: Stance) => void;
};

export function Feed({ reports, stations, onReport, onVote }: Props) {
  const nameOf = (id: string) => stations.find((station) => station.id === id)?.name ?? id;
  return (
    <>
      <button className="primary wide" onClick={onReport}>Report something here</button>
      {reports === null && <p className="empty">Loading reports</p>}
      {reports?.length === 0 && <p className="empty">No live reports for this station.</p>}
      <ul className="feed">
        {reports?.map((report) => (
          <li key={report.id} className={`report ${report.status.toLowerCase()}`}>
            <div className="report-head">
              <h3>{title(report)}</h3>
              <span className="status">{STATUS[report.status]}</span>
            </div>
            {report.note && <p>{report.note}</p>}
            <p className="meta">
              {nameOf(report.stationId)}, {ago(report.createdAt)}.{' '}
              {report.confirmations} confirmed, {report.denials} denied.
            </p>
            <div className="credibility">
              <meter min={0} max={100} value={report.credibility} aria-label="Credibility" />
              <span>{report.credibility}% credible</span>
            </div>
            {report.suspicious && (
              <p className="warning">Many new accounts said this at the same moment. Treat it with care.</p>
            )}
            {report.scheduleCheck === 'CONTRADICTED' && (
              <p className="warning">This does not match the timetable.</p>
            )}
            <div className="votes">
              <button aria-pressed={report.mine?.stance === 'CONFIRM'} onClick={() => onVote(report.id, 'CONFIRM')}>
                I see it too
              </button>
              <button aria-pressed={report.mine?.stance === 'DENY'} onClick={() => onVote(report.id, 'DENY')}>
                {report.status === 'VERIFIED' ? 'It is over' : 'Not true'}
              </button>
            </div>
            {report.mine && !report.mine.counted && <p className="meta">Your answer is saved but does not count.</p>}
          </li>
        ))}
      </ul>
    </>
  );
}
