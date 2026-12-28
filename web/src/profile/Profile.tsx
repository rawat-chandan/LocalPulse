import { useEffect, useState } from 'react';
import { api, type Activity, type Me, type Station } from '../shared/api';
import { Icon } from '../shared/icons';
import { TrustPanel } from '../trust/TrustPanel';
import { MyReports } from './MyReports';

const COUNTS: [keyof Omit<Activity, 'since' | 'places'>, string][] = [
  ['reports', 'Reports made'],
  ['confirmed', 'Of these, confirmed'],
  ['answers', 'Answers to others'],
  ['coachUpdates', 'Coach crowd updates'],
  ['queueUpdates', 'Ticket queue updates'],
  ['lostPosts', 'Lost and found posts'],
  ['sosAnswers', 'SOS alerts answered'],
];

const month = (at: string) => new Date(at).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' });

type Props = {
  me: Me | null;
  stations: Station[];
  revision: number;
  act: (action: () => Promise<string>) => Promise<void>;
  onSignIn: () => void;
  onSignOut: () => void;
};

/** Who you are and what you did. */
function Details({ me, nameOf, revision, onSignOut }: { me: Me; nameOf: (stationId: string) => string } & Pick<Props, 'revision' | 'onSignOut'>) {
  const [activity, setActivity] = useState<Activity | null>(null);
  useEffect(() => {
    let current = true;
    api.activity().then((next) => current && setActivity(next)).catch(() => undefined);
    return () => { current = false; };
  }, [revision]);
  return (
    <>
      <section className="score">
        <span className="badge"><Icon name="person" /></span>
        <h2>{me.handle}</h2>
        {activity && <p>On LocalPulse since {month(activity.since)}</p>}
        <p>Reporting name: {me.nickname ? <b>{me.nickname}</b>
          : <>none yet. <button className="link" onClick={() => document.getElementById('nickname')?.focus()}>Pick one</button></>}</p>
        <p className="meta">Only you see {me.handle}. {me.nickname
          ? 'Others see your reporting name on the leaderboard, and with your trust level and badges on your reports.'
          : 'On your reports, others see "A commuter", your trust level and your badges.'}</p>
        <button className="link" onClick={onSignOut}>Sign out</button>
      </section>
      {activity && (
        <>
          <section>
            <h2>What you have done</h2>
            <dl className="counts">
              {COUNTS.map(([key, name]) => <div key={key}><dt>{name}</dt><dd>{activity[key]}</dd></div>)}
            </dl>
          </section>
          <section>
            <h2>Where you usually report from</h2>
            {activity.places.length === 0 ? <p className="empty">Your stations show here after your first report.</p> : (
              <ul className="history">
                {activity.places.map((place) => (
                  <li key={place.stationId}><b>{nameOf(place.stationId)}</b><span>{place.reports} {place.reports === 1 ? 'report' : 'reports'}</span></li>
                ))}
              </ul>
            )}
            <p className="meta">Only you can see this.</p>
          </section>
        </>
      )}
      <MyReports nameOf={nameOf} revision={revision} />
    </>
  );
}

export function Profile({ me, stations, revision, act, onSignIn, onSignOut }: Props) {
  const nameOf = (id: string) => stations.find((station) => station.id === id)?.name ?? id;
  return (
    <>
      {me && <Details me={me} nameOf={nameOf} revision={revision} onSignOut={onSignOut} />}
      <TrustPanel me={me} nameOf={nameOf} revision={revision} act={act} onSignIn={onSignIn} />
    </>
  );
}
