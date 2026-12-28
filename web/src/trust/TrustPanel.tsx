import type { Me, Station } from '../shared/api';
import { Badges } from '../community/Badges';
import { Leaders } from '../community/Leaders';
import { Icon } from '../shared/icons';
import { REPORT_TYPES, ago } from '../shared/text';
import { MyReports } from './MyReports';

/** Matches established-weight in the server config: from here on, a voice is no longer "new". */
const ESTABLISHED = 10;

function level(me: Me) {
  if (me.moderator) return ['Moderator', 'Your word alone settles a report.'];
  if (me.established) return ['Trusted commuter', 'Two trusted commuters who agree can settle a report.'];
  return ['New commuter', `Reach ${ESTABLISHED} to become trusted. About two correct reports will do it.`];
}

function Dial({ score }: { score: number }) {
  const length = Math.PI * 80;
  return (
    <svg className="dial" viewBox="0 0 200 116" role="img" aria-label={`Trust score ${score} out of 100`}>
      <path d="M20 104a80 80 0 0 1 160 0" className="dial-track" />
      <path d="M20 104a80 80 0 0 1 160 0" className="dial-value" strokeDasharray={`${(score / 100) * length} ${length}`} />
      <text x="100" y="96" textAnchor="middle">{score}</text>
    </svg>
  );
}

type Props = {
  me: Me | null;
  stations: Station[];
  revision: number;
  act: (action: () => Promise<string>) => Promise<void>;
  onSignIn: () => void;
  onSignOut: () => void;
};

export function Profile({ me, stations, revision, act, onSignIn, onSignOut }: Props) {
  const [name, meaning] = me ? level(me) : [];
  const nameOf = (id: string) => stations.find((station) => station.id === id)?.name ?? id;
  return (
    <>
      {me ? (
        <section className="score">
          <h2>{me.nickname ?? me.handle}</h2>
          <Dial score={me.trustScore} />
          <h3>{name}</h3>
          <p>{meaning}</p>
          <p className="meta">{me.nickname
            ? 'Others see this name on the leaderboard, and with your trust level and badges on your reports.'
            : 'Only you see this account name. On your reports, others see "A commuter", your trust level and your badges.'}</p>
          <button className="link" onClick={onSignOut}>Sign out</button>
        </section>
      ) : (
        <section className="score">
          <span className="badge"><Icon name="shield" /></span>
          <h2>Build your trust score</h2>
          <p>The more often you are right, the more your reports count.</p>
          <button className="primary" onClick={onSignIn}>Sign in or sign up</button>
        </section>
      )}
      {me && me.history.length > 0 && (
        <section>
          <h2>How your score changed</h2>
          <ul className="history">
            {me.history.map((item) => (
              <li key={item.reportId}>
                <span>
                  <b>{item.outcome === 'WRONG' ? 'You were wrong' : item.amount > 0 ? 'You were right' : 'You were right, daily limit reached'}</b>
                  <small>{item.type && `${REPORT_TYPES[item.type]} at ${nameOf(item.stationId!)}, `}{ago(item.at)}</small>
                </span>
                {!me.moderator && <span className={item.after > item.before ? 'up' : item.after < item.before ? 'down' : ''}>
                  {item.after === item.before ? `Stays ${item.after}` : `${item.before} to ${item.after}`}
                </span>}
              </li>
            ))}
          </ul>
          <p className="meta">Old results count less as time passes, so the score also drops slowly by itself.</p>
        </section>
      )}
      {me && <Badges revision={revision} />}
      {me && <MyReports nameOf={nameOf} revision={revision} />}
      <Leaders signedIn={me !== null} revision={revision} act={act} />
      <h2>How trust works</h2>
      <ul className="rules">
        <li><b>Start near 0</b>New accounts together can never confirm a report.</li>
        <li><b>Right earns</b>You gain when a report you backed is confirmed, up to 3 times a day.</li>
        <li><b>Wrong costs double</b>And three times as much if it was part of a rush of fakes.</li>
        <li><b>Be there</b>Only answers given near the station count.</li>
      </ul>
    </>
  );
}
