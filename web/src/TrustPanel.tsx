import type { Me } from './api';
import { ago } from './text';

export function TrustPanel({ me, onSignIn, onSignOut }: { me: Me | null; onSignIn: () => void; onSignOut: () => void }) {
  return (
    <>
      {me ? (
        <section className="score">
          <p><b>{me.trustScore}</b> out of 100</p>
          <p>
            {me.handle}.{' '}
            {me.moderator ? 'You are a moderator, so your word settles a report.'
              : me.established ? 'Your reports carry real weight.'
                : 'Your reports carry little weight until a few of them turn out right.'}
          </p>
          <button className="link" onClick={onSignOut}>Sign out</button>
        </section>
      ) : (
        <button className="primary wide" onClick={onSignIn}>Sign in to see your score</button>
      )}
      <h2>How trust works</h2>
      <ul className="rules">
        <li>Everyone starts close to 0. New accounts together can never confirm a report.</li>
        <li>You gain trust when a report you backed is confirmed, up to 3 times a day.</li>
        <li>A wrong report costs twice what a right one earns.</li>
        <li>Only reports made near the station count.</li>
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
