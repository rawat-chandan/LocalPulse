import type { Me } from './api';
import { Icon } from './icons';
import { ago } from './text';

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

export function TrustPanel({ me, onSignIn, onSignOut }: { me: Me | null; onSignIn: () => void; onSignOut: () => void }) {
  const [name, meaning] = me ? level(me) : [];
  return (
    <>
      {me ? (
        <section className="score">
          <Dial score={me.trustScore} />
          <h2>{name}</h2>
          <p>{meaning}</p>
          <p className="meta">Other commuters never see who you are. Your account is {me.handle}.</p>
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
      <h2>How trust works</h2>
      <ul className="rules">
        <li><b>Start near 0</b>New accounts together can never confirm a report.</li>
        <li><b>Right earns</b>You gain when a report you backed is confirmed, up to 3 times a day.</li>
        <li><b>Wrong costs double</b>And three times as much if it was part of a rush of fakes.</li>
        <li><b>Be there</b>Only answers given near the station count.</li>
      </ul>
      {me && me.history.length > 0 && (
        <>
          <h2>Recent changes</h2>
          <ul className="history">
            {me.history.map((item) => (
              <li key={item.reportId}>
                <span>{item.outcome === 'WRONG' ? 'You were wrong' : item.amount > 0 ? 'You were right' : 'You were right, daily limit reached'}</span>
                <span className="meta">{ago(item.at)}</span>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}
