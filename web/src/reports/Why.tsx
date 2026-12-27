import { useEffect, useState } from 'react';
import { api, type Explanation, type Report, type Side } from '../shared/api';

const people = (count: number, one: string, many: string) => `${count} ${count === 1 ? one : many}`;

function SideRows({ name, side, onBoard = 0 }: { name: string; side: Side; onBoard?: number }) {
  const nobody = side.trusted + side.fresh + side.ignored === 0;
  return (
    <div>
      <h4>{name}</h4>
      <ul>
        {nobody && <li><span>Nobody yet</span><b>0</b></li>}
        {side.trusted > 0 && (
          <li>
            <span>{people(side.trusted, 'trusted commuter', 'trusted commuters')}{side.moderator && ', with a moderator'}</span>
            <b>+{side.trustedWeight.toFixed(2)}</b>
          </li>
        )}
        {side.fresh > 0 && (
          <li>
            <span>
              {people(side.fresh, 'new account', 'new accounts')}
              {side.burst ? ', all at once, so ignored' : side.fresh > 1 ? ', sharing one small limit' : ''}
            </span>
            <b>+{side.freshWeight.toFixed(2)}</b>
          </li>
        )}
        {side.ignored > 0 && (
          <li><span>{people(side.ignored, 'answer', 'answers')} from outside the station</span><b>0</b></li>
        )}
      </ul>
      {onBoard > 0 && <p className="meta">Includes {people(onBoard, 'person', 'people')} who rode this train.</p>}
    </div>
  );
}

function verdict(why: Explanation) {
  const lead = why.support - why.oppose;
  if (why.status === 'VERIFIED') return 'Trusted commuters agreed by a clear lead, so this is confirmed.';
  if (why.status === 'DISPUTED') return 'Trusted commuters are on both sides, so nothing is decided yet.';
  if (why.status === 'CLEARED') return 'This was true, and commuters say it is over.';
  if (why.status === 'REJECTED') return 'Trusted commuters said this is false.';
  const [side, action] = lead >= 0 ? [why.confirm, 'confirm'] : [why.deny, 'reject'];
  const missing = side.moderator ? 0 : Math.max(0, why.trustedNeeded - side.trusted);
  if (missing > 0) return `It takes ${people(missing, 'more trusted commuter', 'more trusted commuters')} to ${action} this.`;
  return `One side needs a lead of ${why.leadNeeded.toFixed(1)}. It is ${Math.abs(lead).toFixed(2)} now.`;
}

export function Why({ report }: { report: Report }) {
  const [why, setWhy] = useState<Explanation | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let current = true;
    api.why(report.id)
      .then((next) => { if (current) { setWhy(next); setFailed(false); } })
      .catch(() => current && setFailed(true));
    return () => { current = false; };
  }, [report]);

  if (failed && !why) return <p className="why">Could not load the details.</p>;
  if (!why) return <p className="why">Adding it up</p>;
  return (
    <div className="why">
      <p><b>{verdict(why)}</b></p>
      <div className="why-sides">
        <SideRows name="Say it is true" side={why.confirm} />
        <SideRows name="Say it is not" side={why.deny} onBoard={why.onBoard} />
      </div>
      {why.scheduleHalved && <p>The timetable does not fit this claim, so support counts half.</p>}
    </div>
  );
}
