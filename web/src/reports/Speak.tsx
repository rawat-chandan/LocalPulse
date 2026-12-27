import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError, api, type SpokenReport } from '../shared/api';
import { Icon } from '../shared/icons';

const LANGUAGES = [
  ['hi-IN', 'हिंदी', 'ट्रेन दस मिनट लेट है'],
  ['mr-IN', 'मराठी', 'ट्रेन दहा मिनिटे उशिरा आहे'],
  ['en-IN', 'English', 'The train is 10 minutes late'],
] as const;

const PROBLEMS: Record<string, string> = {
  'not-allowed': 'The microphone is blocked. Allow it in your browser, or type below.',
  'service-not-allowed': 'Your browser does not allow speech here. Type below.',
  'no-speech': 'Nothing was heard. Try again, or type below.',
  'audio-capture': 'No microphone was found. Type below.',
  network: 'Speech needs the internet. Type below.',
  'language-not-supported': 'Your browser cannot hear this language. Type below.',
};

/** The part of the browser's speech recognition used here. TypeScript does not ship these types. */
type Recognition = {
  lang: string;
  interimResults: boolean;
  onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
  onerror: (event: { error: string }) => void;
  onend: () => void;
  start: () => void;
  stop: () => void;
  abort: () => void;
};

const Recognizer = ((window as any).SpeechRecognition ?? (window as any).webkitSpeechRecognition) as (new () => Recognition) | undefined;

type Props = { onDraft: (draft: SpokenReport, text: string) => void };

export function Speak({ onDraft }: Props) {
  const [language, setLanguage] = useState<string>(() => localStorage.getItem('localpulse.speech') ?? 'hi-IN');
  const [text, setText] = useState('');
  const [listening, setListening] = useState(false);
  const [problem, setProblem] = useState('');
  const [busy, setBusy] = useState(false);
  const recognition = useRef<Recognition | null>(null);
  const [, , example] = LANGUAGES.find(([id]) => id === language) ?? LANGUAGES[0];

  useEffect(() => () => recognition.current?.abort(), []);

  const pick = (id: string) => {
    recognition.current?.abort();
    localStorage.setItem('localpulse.speech', id);
    setLanguage(id);
  };

  const listen = () => {
    if (!Recognizer) return;
    if (listening) return recognition.current?.stop();
    const next = new Recognizer();
    next.lang = language;
    next.interimResults = true;
    next.onresult = ({ results }) => setText(Array.from(results, (result) => result[0].transcript).join(' ').slice(0, 280));
    next.onerror = ({ error }) => error !== 'aborted' && setProblem(PROBLEMS[error] ?? 'That did not work. Type below.');
    next.onend = () => setListening(false);
    recognition.current = next;
    setProblem('');
    setListening(true);
    next.start();
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    recognition.current?.abort();
    setBusy(true);
    try {
      onDraft(await api.draft(text), text);
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : 'Cannot reach LocalPulse. Check your connection.');
      setBusy(false);
    }
  };

  return (
    <form className="speak" onSubmit={submit}>
      <div className="chips three" role="group" aria-label="Language">
        {LANGUAGES.map(([id, name]) => (
          <button key={id} type="button" lang={id} aria-pressed={language === id} onClick={() => pick(id)}>{name}</button>
        ))}
      </div>
      {Recognizer ? (
        <button type="button" className="mic" aria-pressed={listening} onClick={listen}>
          <Icon name="mic" /> {listening ? 'Listening. Tap to stop' : 'Tap and speak'}
        </button>
      ) : (
        <p className="hint">This browser cannot listen. Type your sentence instead.</p>
      )}
      {problem && <p className="error" role="alert">{problem}</p>}
      <label>
        What you said, or type it
        <textarea lang={language} rows={2} maxLength={280} required placeholder={example} value={text}
          onChange={(event) => setText(event.target.value)} />
      </label>
      <button className="primary" disabled={busy || !text.trim()}>Fill in the report</button>
      <p className="hint">You can check everything before it is sent.
        {Recognizer && ' Your browser turns speech into text, and may send the sound to its maker to do it. LocalPulse never gets the sound.'}</p>
    </form>
  );
}
