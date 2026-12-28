import { useEffect, useState } from 'react';
import { api, type BadgeId, type BadgeProgress } from '../shared/api';
import { Icon, type IconName } from '../shared/icons';

export const BADGES: Record<BadgeId, { name: string; how: string; icon: IconName }> = {
  FIRST_RIGHT: { name: 'First catch', how: 'Be right once', icon: 'flag' },
  FIVE_IN_A_ROW: { name: 'On a roll', how: '5 right in a row', icon: 'bolt' },
  FAKE_SPOTTER: { name: 'Fake spotter', how: 'Help reject 3 fakes', icon: 'mask' },
  LINE_REGULAR: { name: 'Line regular', how: '10 right on one line', icon: 'train' },
  TEN_RIGHT: { name: 'Reliable', how: '10 right', icon: 'star' },
  FIFTY_RIGHT: { name: 'Lifeline', how: '50 right', icon: 'crown' },
};

const RING = 2 * Math.PI * 29;

export function Badges({ revision }: { revision: number }) {
  const [badges, setBadges] = useState<BadgeProgress[]>([]);
  useEffect(() => {
    let current = true;
    api.badges().then((next) => current && setBadges(next)).catch(() => undefined);
    return () => { current = false; };
  }, [revision]);

  if (badges.length === 0) return null;
  return (
    <>
      <h2>Badges <span className="meta">{badges.filter((item) => item.earned).length} of {badges.length}</span></h2>
      <ul className="badges">
        {badges.map((item) => {
          const badge = BADGES[item.badge];
          return (
            <li key={item.badge} className={item.earned ? 'earned' : ''}>
              <span className="medal">
                <svg viewBox="0 0 64 64" aria-hidden="true">
                  <circle cx="32" cy="32" r="29" />
                  <circle cx="32" cy="32" r="29" className="ring" strokeDasharray={`${(item.have / item.needed) * RING} ${RING}`} />
                </svg>
                <Icon name={badge.icon} />
              </span>
              <b>{badge.name}</b>
              <small>{badge.how}</small>
              <small className="count">{item.earned ? 'Earned' : `${item.have} of ${item.needed}`}</small>
            </li>
          );
        })}
      </ul>
    </>
  );
}
