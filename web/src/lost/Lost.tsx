import { useEffect, useState, type FormEvent } from 'react';
import { api, type Chat, type Line, type LostCategory, type LostItem, type LostKind } from '../shared/api';
import { Dialog } from '../shared/Dialog';
import { Icon } from '../shared/icons';
import { CATEGORIES, ago, mumbaiDay } from '../shared/text';

type Act = (action: () => Promise<string>) => Promise<void>;
type Props = {
  line: Line;
  stationId: string;
  signedIn: boolean;
  revision: number;
  act: Act;
  onSignIn: () => void;
};

const DAYS = ['Today', 'Yesterday', '2 days ago', '3 days ago', '4 days ago', '5 days ago', '6 days ago', '7 days ago'];

function PostForm({ kind, line, stationId, act, onClose }: { kind: LostKind; line: Line; stationId: string; act: Act; onClose: () => void }) {
  const [category, setCategory] = useState<LostCategory | null>(null);
  const [place, setPlace] = useState(stationId);
  const [coach, setCoach] = useState('');
  const [day, setDay] = useState(0);
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!category) return;
    setBusy(true);
    await act(async () => {
      const item = await api.postLost({
        kind, category, lineId: line.id, stationId: place, coach: coach ? Number(coach) : null,
        happenedOn: mumbaiDay(day), description,
      });
      onClose();
      return item.matches > 0 ? 'Posted. There may already be a match, look for the marked posts.' : 'Posted for everyone on this line.';
    });
    setBusy(false);
  };

  return (
    <Dialog title={kind === 'LOST' ? 'I lost something' : 'I found something'} onClose={onClose}>
      <form onSubmit={submit}>
        <fieldset>
          <legend>What is it?</legend>
          <div className="chips three">
            {(Object.keys(CATEGORIES) as LostCategory[]).map((id) => (
              <button key={id} type="button" aria-pressed={category === id} onClick={() => setCategory(id)}>{CATEGORIES[id]}</button>
            ))}
          </div>
        </fieldset>
        <label>
          {kind === 'LOST' ? 'Where did you get off?' : 'Where did you find it?'}
          <select value={place} onChange={(event) => setPlace(event.target.value)}>
            {line.stations.map((station) => <option key={station.id} value={station.id}>{station.name}</option>)}
          </select>
        </label>
        <div className="pair">
          <label>
            When
            <select value={day} onChange={(event) => setDay(Number(event.target.value))}>
              {DAYS.map((name, index) => <option key={name} value={index}>{name}</option>)}
            </select>
          </label>
          <label>
            Coach (optional)
            <input type="number" inputMode="numeric" min="1" max="15" placeholder="e.g. Coach 4" value={coach} onChange={(event) => setCoach(event.target.value)} />
          </label>
        </div>
        <label>
          Short description
          <input required maxLength={200} value={description} onChange={(event) => setDescription(event.target.value)} />
        </label>
        <p className="hint">
          {kind === 'FOUND'
            ? 'Leave one detail out, such as what is inside. Ask people for it, so only the real owner can claim it.'
            : 'Do not post phone numbers or ID numbers. People can write to you here.'}
        </p>
        <button className="primary" disabled={busy || !category}>{category ? 'Post it' : 'Pick what it is'}</button>
      </form>
    </Dialog>
  );
}

function ChatBox({ item, chat, onSend }: { item: LostItem; chat: Chat | null; onSend: (body: string, chatId: string | null) => Promise<boolean> }) {
  const [body, setBody] = useState('');
  const [busy, setBusy] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    if (await onSend(body, chat?.id ?? null)) setBody('');
    setBusy(false);
  };
  return (
    <div className="chat">
      {chat && (
        <ul>
          {chat.messages.map((message, index) => (
            <li key={index} className={message.mine ? 'me' : ''}>{message.body}<small>{ago(message.at)}</small></li>
          ))}
        </ul>
      )}
      <form onSubmit={submit}>
        <input required maxLength={300} aria-label="Message" value={body} onChange={(event) => setBody(event.target.value)}
          placeholder={chat ? 'Reply' : item.kind === 'FOUND' ? 'Say how it is yours' : 'Say where you saw it'} />
        <button className="primary" disabled={busy}>Send</button>
      </form>
    </div>
  );
}

function Chats({ item, revision, act, onClose }: { item: LostItem; revision: number; act: Act; onClose: () => void }) {
  const [chats, setChats] = useState<Chat[] | null>(null);
  useEffect(() => {
    let current = true;
    api.chats(item.id).then((next) => current && setChats(next)).catch(() => current && setChats([]));
    return () => { current = false; };
  }, [item.id, revision]);

  const send = async (body: string, chatId: string | null) => {
    let sent = false;
    await act(async () => {
      setChats(await api.write(item.id, body, chatId));
      sent = true;
      return 'Sent.';
    });
    return sent;
  };

  return (
    <Dialog title={item.description} onClose={onClose}>
      {chats === null && <p className="empty">Loading messages</p>}
      {chats?.length === 0 && item.mine && <p className="empty">Nobody has written yet.</p>}
      {chats && !item.mine && <ChatBox item={item} chat={chats[0] ?? null} onSend={send} />}
      {item.mine && chats?.map((chat, index) => (
        <section key={chat.id}>
          <h3>Person {index + 1}</h3>
          <ChatBox item={item} chat={chat} onSend={send} />
        </section>
      ))}
      <p className="hint">Meet in public, such as the station master's office. Never pay to get an item back.</p>
    </Dialog>
  );
}

export function Lost({ line, stationId, signedIn, revision, act, onSignIn }: Props) {
  const [items, setItems] = useState<LostItem[] | null>(null);
  const [show, setShow] = useState<LostKind | null>(null);
  const [posting, setPosting] = useState<LostKind | null>(null);
  const [open, setOpen] = useState<LostItem | null>(null);

  useEffect(() => {
    let current = true;
    api.lost(line.id).then((next) => current && setItems(next)).catch(() => current && setItems((old) => old ?? []));
    return () => { current = false; };
  }, [line.id, revision, signedIn]);

  const nameOf = (id: string) => line.stations.find((station) => station.id === id)?.name ?? id;
  const post = (kind: LostKind) => (signedIn ? setPosting(kind) : onSignIn());
  const visible = items?.filter((item) => !show || item.kind === show);
  const mine = items?.filter((item) => item.mine && item.matches > 0) ?? [];
  const couldMatch = (item: LostItem) => !item.mine && mine.some((own) => own.kind !== item.kind && own.category === item.category
    && Math.abs(Date.parse(own.happenedOn) - Date.parse(item.happenedOn)) <= 3 * 86_400_000);

  return (
    <>
      <div className="post-buttons">
        <button onClick={() => post('LOST')}><b>I lost something</b><span>on the {line.name} line</span></button>
        <button onClick={() => post('FOUND')}><b>I found something</b><span>help it get home</span></button>
      </div>
      <div className="chips three filter" role="group" aria-label="Show">
        {([[null, 'All'], ['LOST', 'Lost'], ['FOUND', 'Found']] as const).map(([kind, name]) => (
          <button key={name} aria-pressed={show === kind} onClick={() => setShow(kind)}>{name}</button>
        ))}
      </div>
      {!visible && <p className="empty">Loading posts</p>}
      {visible?.length === 0 && <div className="empty"><Icon name="bag" /><p>No posts on the {line.name} line.</p></div>}
      <ul className="feed">
        {visible?.map((item) => (
          <li key={item.id} className={`report ${item.kind.toLowerCase()}`}>
            <div className="report-head">
              <span className="badge"><Icon name="bag" /></span>
              <div>
                <h3>{item.description}</h3>
                <p className="meta">
                  {CATEGORIES[item.category]}, {nameOf(item.stationId)}{item.coach && `, coach ${item.coach}`}, {DAYS[
                    Math.round((Date.parse(mumbaiDay()) - Date.parse(item.happenedOn)) / 86_400_000)]?.toLowerCase() ?? item.happenedOn}
                </p>
              </div>
              <span className="tag">{item.kind === 'LOST' ? 'Lost' : 'Found'}</span>
            </div>
            {couldMatch(item) && <p className="warning"><b>Could be yours.</b> It matches something you posted.</p>}
            {item.mine && item.matches > 0 && <p className="warning">{item.matches} possible {item.matches === 1 ? 'match' : 'matches'} on this line.</p>}
            <div className="votes">
              <button onClick={() => (signedIn ? setOpen(item) : onSignIn())}>
                {item.mine ? 'Messages' : item.kind === 'FOUND' ? 'It is mine' : 'I have seen it'}{item.messages > 0 && <span>{item.messages}</span>}
              </button>
              {item.mine && (
                <button onClick={() => act(async () => { await api.returned(item.id); return 'Great. The post is closed.'; })}>
                  {item.kind === 'LOST' ? 'I got it back' : 'Given back'}
                </button>
              )}
            </div>
          </li>
        ))}
      </ul>
      {posting && <PostForm kind={posting} line={line} stationId={stationId} act={act} onClose={() => setPosting(null)} />}
      {open && <Chats item={open} revision={revision} act={act} onClose={() => setOpen(null)} />}
    </>
  );
}
