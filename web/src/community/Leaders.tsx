import { useEffect, useState, type FormEvent } from 'react';
import { api, type Leaderboard } from '../shared/api';

type Props = { signedIn: boolean; revision: number; act: (action: () => Promise<string>) => Promise<void> };

export function Leaders({ signedIn, revision, act }: Props) {
  const [board, setBoard] = useState<Leaderboard | null>(null);
  const [name, setName] = useState('');
  useEffect(() => {
    let current = true;
    api.leaderboard().then((next) => current && setBoard(next)).catch(() => undefined);
    return () => { current = false; };
  }, [signedIn, revision]);

  if (!board) return null;
  const join = (event: FormEvent) => {
    event.preventDefault();
    act(async () => {
      setBoard(await api.setNickname(name.trim()));
      return 'You are on the leaderboard once you have points.';
    });
  };
  const leave = () => act(async () => {
    setBoard(await api.setNickname(null));
    return 'You are off the leaderboard.';
  });

  return (
    <section>
      <h2>Most reliable commuters</h2>
      <p className="meta">Last {board.days} days. A right report is 1 point, a wrong one costs 2 or more.</p>
      {board.rows.length === 0 && <p className="empty">Nobody is on the board yet.</p>}
      <ol className="leaders">
        {board.rows.map((row) => (
          <li key={row.nickname} className={row.mine ? 'mine' : ''}>
            <b className={row.rank <= 3 ? 'rank podium' : 'rank'}>{row.rank}</b>
            <span>{row.nickname}{row.mine && ' (you)'}<small>{row.right} right, {row.wrong} wrong</small></span>
            <b>{row.points}</b>
          </li>
        ))}
      </ol>
      {signedIn && (board.nickname ? (
        <p className="meta">You are listed as {board.nickname}. <button className="link" onClick={leave}>Leave the leaderboard</button></p>
      ) : (
        <form className="join" onSubmit={join}>
          <label htmlFor="nickname">Want to be on it? Pick a name. Others also see it on your reports.</label>
          <input id="nickname" required minLength={3} maxLength={20} autoComplete="off" value={name} onChange={(event) => setName(event.target.value)} />
          <button className="primary">Join</button>
        </form>
      ))}
    </section>
  );
}
