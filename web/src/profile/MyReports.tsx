import { useEffect, useState } from 'react';
import { api, type Report } from '../shared/api';
import { STATUS, ago, title } from '../shared/text';

const OPEN: Report['status'][] = ['UNVERIFIED', 'DISPUTED'];

/** An open report that ran out of time was never decided, and cost nothing. */
const result = (report: Report) =>
  OPEN.includes(report.status) && Date.parse(report.expiresAt) < Date.now() ? 'Ended, not confirmed' : STATUS[report.status];

type Props = { nameOf: (stationId: string) => string; revision: number };

export function MyReports({ nameOf, revision }: Props) {
  const [reports, setReports] = useState<Report[] | null>(null);
  useEffect(() => {
    let current = true;
    api.myReports().then((next) => current && setReports(next)).catch(() => undefined);
    return () => { current = false; };
  }, [revision]);

  if (!reports) return null;
  return (
    <section>
      <h2>Your reports</h2>
      {reports.length === 0 && <p className="empty">You have not reported anything yet.</p>}
      <ul className="history">
        {reports.map((report) => (
          <li key={report.id}>
            <span><b>{title(report)}</b><small>{nameOf(report.stationId)}, {ago(report.createdAt)}</small></span>
            <span className={report.status === 'VERIFIED' ? 'up' : report.status === 'REJECTED' ? 'down' : ''}>{result(report)}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}
