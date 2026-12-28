import { useState } from 'react';
import { session, type Report, type Stance, type Station } from '../shared/api';
import { Reporter } from '../community/Reporter';
import { Icon, TYPE_ICON } from '../shared/icons';
import { useSavedAt } from '../offline/status';
import { NOT_COUNTED, STATUS, ago, title } from '../shared/text';
import { Why } from './Why';

type Props = {
  reports: Report[] | null;
  stations: Station[];
  stationName: string;
  onReport: () => void;
  onVote: (id: string, stance: Stance) => Promise<void>;
  onEdit: (report: Report) => void;
  onDelete: (id: string) => Promise<void>;
};

/** Nobody confirms their own report, so its author gets these instead of the answers. */
function OwnActions({ report, onEdit, onDelete }: { report: Report } & Pick<Props, 'onEdit' | 'onDelete'>) {
  const [sure, setSure] = useState(false);
  const [busy, setBusy] = useState(false);
  if (!report.own?.canDelete) return <p className="meta">Your report. Others confirmed it, so it stays.</p>;
  if (sure) {
    return (
      <div className="votes">
        <button disabled={busy} className="danger" onClick={async () => { setBusy(true); await onDelete(report.id); setBusy(false); }}>Yes, delete it</button>
        <button disabled={busy} onClick={() => setSure(false)}>Keep it</button>
      </div>
    );
  }
  return (
    <>
      <p className="meta">Your report. {report.confirmations + report.denials > (report.mine?.counted ? 1 : 0) ? 'Others have answered it.' : 'Waiting for others to confirm it.'}</p>
      <div className="votes">
        {report.own.canEdit && <button onClick={() => onEdit(report)}>Edit</button>}
        <button onClick={() => setSure(true)}>Delete</button>
      </div>
    </>
  );
}

function Card({ report, place, onVote, onEdit, onDelete }: { report: Report; place: string } & Pick<Props, 'onVote' | 'onEdit' | 'onDelete'>) {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const vote = async (stance: Stance) => {
    setBusy(true);
    await onVote(report.id, stance);
    setBusy(false);
  };
  return (
    <li className={`report ${report.suspicious && report.status !== 'VERIFIED' ? 'flagged' : report.status.toLowerCase()}`}>
      <div className="report-head">
        <span className="badge"><Icon name={TYPE_ICON[report.type]} /></span>
        <div>
          <h3>{title(report)}</h3>
          <p className="meta">{place}, {ago(report.createdAt)}</p>
        </div>
        <span className="status">{STATUS[report.status]}</span>
      </div>
      {report.note && <p>{report.note}</p>}
      {report.suspicious && (
        <p className="warning">Many new accounts said this at the same moment. Treat it with care.</p>
      )}
      {report.scheduleCheck === 'CONTRADICTED' && <p className="warning">This does not match the timetable.</p>}
      <button className="trust-row" aria-expanded={open} onClick={() => setOpen(!open)}>
        <span className="percent">{report.credibility}% <small>credible</small></span>
        <span className="track" aria-hidden="true"><i style={{ width: `${report.credibility}%` }} /></span>
        <span className="why-link">{open ? 'Hide' : 'Why?'}</span>
      </button>
      {open && !report.own && session.get() && <Reporter reportId={report.id} />}
      {open && <Why report={report} />}
      {report.own ? <OwnActions report={report} onEdit={onEdit} onDelete={onDelete} /> : <div className="votes">
        <button disabled={busy} className="yes" aria-pressed={report.mine?.stance === 'CONFIRM'} onClick={() => vote('CONFIRM')}>
          <Icon name="yes" /> I see it too <span>{report.confirmations}</span>
        </button>
        <button disabled={busy} className="no" aria-pressed={report.mine?.stance === 'DENY'} onClick={() => vote('DENY')}>
          <Icon name="no" /> {report.status === 'VERIFIED' ? 'It is over' : 'Not true'} <span>{report.denials}</span>
        </button>
      </div>}
      {report.mine && !report.mine.counted && <p className="warning">{NOT_COUNTED[report.mine.locationCheck]}{report.confirmations === 0 && report.mine.stance === 'CONFIRM' && ' Only you can see it for now.'}</p>}
    </li>
  );
}

export function Feed({ reports, stations, stationName, onReport, onVote, onEdit, onDelete }: Props) {
  const offline = useSavedAt() !== null;
  if (reports === null) return <p className="empty">{offline ? 'No saved updates for this station. They load when the network is back.' : 'Loading reports'}</p>;
  if (reports.length === 0) {
    return (
      <div className="empty">
        <Icon name="train" />
        <p><b>All quiet at {stationName}</b></p>
        <p>Nobody has reported a problem here. See one?</p>
        <button className="primary" onClick={onReport}>Report it</button>
      </div>
    );
  }
  const nameOf = (id: string) => stations.find((station) => station.id === id)?.name ?? id;
  return (
    <ul className="feed">
      {reports.map((report) => <Card key={report.id} report={report} place={nameOf(report.stationId)} onVote={onVote} onEdit={onEdit} onDelete={onDelete} />)}
    </ul>
  );
}
