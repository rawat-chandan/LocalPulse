import { useCallback, useEffect, useState } from 'react';
import { ApiError, api, locate, session, type Departure, type Line, type Me, type Position, type Report } from './api';
import { Feed } from './Feed';
import { ReportForm } from './ReportForm';
import { SignIn } from './SignIn';
import { Trains } from './Trains';
import { TrustPanel } from './TrustPanel';
import { NOT_COUNTED } from './text';

type Tab = 'reports' | 'trains' | 'trust';

const saved = (key: string, fallback: string) => localStorage.getItem(`localpulse.${key}`) ?? fallback;

const notCounted = (report: Report) => NOT_COUNTED[report.mine?.locationCheck ?? 'NO_LOCATION'];

export function App() {
  const [demo, setDemo] = useState(false);
  const [atStation, setAtStation] = useState(true);
  const [lines, setLines] = useState<Line[]>([]);
  const [lineId, setLineId] = useState(() => saved('line', 'western'));
  const [stationId, setStationId] = useState(() => saved('station', 'dadar'));
  const [tab, setTab] = useState<Tab>('reports');
  const [reports, setReports] = useState<Report[] | null>(null);
  const [departures, setDepartures] = useState<Departure[]>([]);
  const [me, setMe] = useState<Me | null>(null);
  const [dialog, setDialog] = useState<'sign-in' | 'report' | null>(null);
  const [message, setMessage] = useState('');
  const [revision, setRevision] = useState(0);

  const line = lines.find((item) => item.id === lineId);
  const station = line?.stations.find((item) => item.id === stationId);

  const fail = useCallback((error: unknown) => {
    if (error instanceof ApiError && error.status === 401) {
      setMe(null);
      setDialog('sign-in');
    }
    setMessage(error instanceof ApiError ? error.message : 'Cannot reach LocalPulse. Check your connection.');
  }, []);

  const loadMe = useCallback(() => {
    if (session.get()) api.me().then(setMe).catch(() => setMe(null));
  }, []);

  useEffect(() => {
    api.config().then((config) => setDemo(config.demo)).catch(fail);
    api.lines().then(setLines).catch(fail);
    loadMe();
  }, [fail, loadMe]);

  useEffect(() => {
    if (!line) return;
    if (!station) return setStationId(line.stations[0].id);
    localStorage.setItem('localpulse.line', lineId);
    localStorage.setItem('localpulse.station', stationId);
    let current = true;
    api.reports(lineId, stationId).then((next) => current && setReports(next)).catch(fail);
    api.departures(lineId, stationId).then((next) => current && setDepartures(next)).catch(fail);
    return () => {
      current = false;
    };
  }, [line, station, lineId, stationId, revision, fail]);

  useEffect(() => {
    const stream = new EventSource(`/api/stream?line=${lineId}`);
    const refresh = () => setRevision((value) => value + 1);
    stream.addEventListener('report', refresh);
    stream.addEventListener('crowd', refresh);
    const timer = setInterval(refresh, 60_000);
    return () => {
      stream.close();
      clearInterval(timer);
    };
  }, [lineId]);

  useEffect(() => {
    if (!message) return;
    const timer = setTimeout(() => setMessage(''), 6000);
    return () => clearTimeout(timer);
  }, [message]);

  const position = async (): Promise<Position | null> =>
    demo && atStation && station ? { lat: station.lat, lon: station.lon, accuracyM: 20 } : locate();

  /** Runs an action that needs an account, then refreshes what it may have changed. */
  const act = async (action: () => Promise<string>) => {
    if (!session.get()) return setDialog('sign-in');
    try {
      setMessage(await action());
      setRevision((value) => value + 1);
      loadMe();
    } catch (error) {
      fail(error);
    }
  };

  return (
    <>
      <header className="top">
        <strong className="brand">LocalPulse</strong>
        {me ? (
          <button className="link" onClick={() => setTab('trust')}>Trust {me.trustScore}</button>
        ) : (
          <button className="link" onClick={() => setDialog('sign-in')}>Sign in</button>
        )}
      </header>

      <nav className="lines" aria-label="Line">
        {lines.map((item) => (
          <button
            key={item.id}
            aria-pressed={item.id === lineId}
            style={{ '--line': item.color } as React.CSSProperties}
            onClick={() => {
              setLineId(item.id);
              setReports(null);
            }}
          >
            {item.name}
          </button>
        ))}
      </nav>

      <label className="sign">
        <span>Station</span>
        <select
          value={stationId}
          onChange={(event) => {
            setStationId(event.target.value);
            setReports(null);
          }}
        >
          {line?.stations.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
        </select>
      </label>

      {demo && (
        <label className="demo">
          <input type="checkbox" checked={atStation} onChange={(event) => setAtStation(event.target.checked)} />
          Demo: act as if I am at this station
        </label>
      )}

      <nav className="tabs" aria-label="View">
        {(['reports', 'trains', 'trust'] as const).map((item) => (
          <button key={item} aria-pressed={tab === item} onClick={() => setTab(item)}>
            {{ reports: 'Reports', trains: 'Trains and crowd', trust: 'My trust' }[item]}
          </button>
        ))}
      </nav>

      <main>
        {tab === 'reports' && line && (
          <Feed
            reports={reports}
            stations={line.stations}
            onReport={() => setDialog(session.get() ? 'report' : 'sign-in')}
            onVote={(id, stance) => act(async () => {
              const result = await api.vote(id, stance, await position());
              return result.mine?.counted ? 'Thanks. Your answer counts.' : notCounted(result);
            })}
          />
        )}
        {tab === 'trains' && station && (
          <Trains
            departures={departures}
            revision={revision}
            onReading={(serviceId, coach, level) => act(async () => {
              const where = await position();
              if (!where) return 'Turn on your location to report the crowd.';
              await api.addCrowd({ serviceId, stationId, coach, level, position: where });
              return `Thanks. Coach ${coach} updated.`;
            })}
          />
        )}
        {tab === 'trust' && (
          <TrustPanel
            me={me}
            onSignIn={() => setDialog('sign-in')}
            onSignOut={() => {
              session.clear();
              setMe(null);
              setRevision((value) => value + 1);
            }}
          />
        )}
      </main>

      {dialog === 'sign-in' && (
        <SignIn
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            loadMe();
            setRevision((value) => value + 1);
          }}
        />
      )}
      {dialog === 'report' && station && (
        <ReportForm
          station={station}
          departures={departures}
          onClose={() => setDialog(null)}
          onSubmit={(body) => act(async () => {
            const result = await api.submit({ ...body, lineId, stationId, position: await position() });
            setDialog(null);
            return result.mine?.counted ? 'Report sent. Others can now confirm it.' : notCounted(result);
          })}
        />
      )}
      <div className="toast" role="status">{message && <p>{message}</p>}</div>
    </>
  );
}
