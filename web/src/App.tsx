import { useCallback, useEffect, useState } from 'react';
import { API, ApiError, api, askLocation, kmBetween, locate, session, type Departure, type Forecasts, type Line, type LineWater, type Located, type Me, type Position, type Report, type SosAlert } from './shared/api';
import { ReservedCoaches } from './boarding/ReservedCoaches';
import { Board } from './network/Board';
import { Feed } from './reports/Feed';
import { Icon } from './shared/icons';
import { Lost } from './lost/Lost';
import { StationOptions } from './network/StationOptions';
import { LineMap } from './network/LineMap';
import { Profile } from './profile/Profile';
import { ReportForm } from './reports/ReportForm';
import { SignIn } from './auth/SignIn';
import { SosBanner, SosDialog } from './sos/Sos';
import { Trains } from './crowd/Trains';
import { WaterCard } from './water/WaterCard';
import { OfflineBar } from './offline/OfflineBar';
import { forgetSaved } from './offline/status';
import { useOutbox } from './offline/outbox';
import { PlatformAlert } from './platform/PlatformAlert';
import { QueueCard } from './queue/QueueCard';
import { LastTrainBanner, LastTrains } from './lasttrain/LastTrains';
import { useLastTrain } from './lasttrain/reminder';
import { NOT_COUNTED, NO_LOCATION } from './shared/text';

const TABS = [['reports', 'Updates', 'pulse'], ['trains', 'Trains', 'train'], ['station', 'Station', 'sign'], ['lost', 'Lost', 'bag'], ['profile', 'Profile', 'person']] as const;

type Tab = 'reports' | 'trains' | 'station' | 'lost' | 'profile';

const DRY: LineWater = { spots: [], mayStop: [] };

const saved = (key: string, fallback: string) => localStorage.getItem(`localpulse.${key}`) ?? fallback;

const notCounted = (report: Report) => NOT_COUNTED[report.mine?.locationCheck ?? 'NO_LOCATION'];

export function App() {
  const [demo, setDemo] = useState(false);
  const [guests, setGuests] = useState(false);
  const [atStation, setAtStation] = useState(true);
  const [lines, setLines] = useState<Line[]>([]);
  const [lineId, setLineId] = useState(() => saved('line', 'western'));
  const [stationId, setStationId] = useState(() => saved('station', 'dadar'));
  const [tab, setTab] = useState<Tab>('reports');
  const [reports, setReports] = useState<Report[] | null>(null);
  const [lineReports, setLineReports] = useState<Report[]>([]);
  const [train, setTrain] = useState<string>();
  const [departures, setDepartures] = useState<Departure[]>([]);
  const [forecasts, setForecasts] = useState<Forecasts | null>(null);
  const [water, setWater] = useState<LineWater>(DRY);
  const [me, setMe] = useState<Me | null>(null);
  const [dialog, setDialog] = useState<'sign-in' | 'report' | 'sos' | null>(null);
  const [editing, setEditing] = useState<Report | null>(null);
  const [alerts, setAlerts] = useState<SosAlert[]>([]);
  const [message, setMessage] = useState('');
  const [waking, setWaking] = useState(false);
  const [revision, setRevision] = useState(0);

  const lastTrain = useLastTrain();

  const line = lines.find((item) => item.id === lineId);
  const station = line?.stations.find((item) => item.id === stationId);

  const fail = useCallback((error: unknown) => {
    if (error instanceof ApiError && error.status === 401) {
      setMe(null);
      setDialog('sign-in');
    }
    setMessage(error instanceof ApiError ? error.message : 'Cannot reach LocalPulse. Check your connection.');
  }, []);

  /** For loading in the background. Without network the bar on top says so, once. */
  const loadFailed = useCallback((error: unknown) => {
    if (error instanceof ApiError) fail(error);
  }, [fail]);

  const loadMe = useCallback(() => {
    if (session.get()) api.me().then(setMe).catch((error) => error instanceof ApiError && setMe(null));
  }, []);

  useEffect(() => {
    let retry: ReturnType<typeof setTimeout>;
    let stopped = false;
    const slow = setTimeout(() => setWaking(true), 4000);
    // A free server sleeps when nobody uses it, so the first answer can take a minute or two.
    const start = async () => {
      try {
        const [config, network] = await Promise.all([api.config(), api.lines()]);
        if (stopped) return;
        clearTimeout(slow);
        setWaking(false);
        setDemo(config.demo);
        setGuests(config.guests);
        setLines(network);
        loadMe();
      } catch {
        if (!stopped) retry = setTimeout(start, 5000);
      }
    };
    void start();
    return () => {
      stopped = true;
      clearTimeout(slow);
      clearTimeout(retry);
    };
  }, [loadMe]);

  useEffect(() => {
    if (!line) return;
    if (!station) return setStationId(line.stations[0].id);
    localStorage.setItem('localpulse.line', lineId);
    localStorage.setItem('localpulse.station', stationId);
    let current = true;
    api.reports(lineId, stationId).then((next) => current && setReports(next)).catch(loadFailed);
    api.lineReports(lineId).then((next) => current && setLineReports(next)).catch(loadFailed);
    api.water(lineId).then((next) => current && setWater(next)).catch(loadFailed);
    api.departures(lineId, stationId).then((next) => current && setDepartures(next)).catch(loadFailed);
    // An extra: without it the app simply shows no forecast.
    api.delays(lineId, stationId).then((next) => current && setForecasts(next)).catch(() => current && setForecasts(null));
    return () => {
      current = false;
    };
  }, [line, station, lineId, stationId, revision, loadFailed]);

  const ready = line !== undefined;
  useEffect(() => {
    if (!ready) return;
    const stream = new EventSource(`${API}/api/stream?line=${lineId}`);
    const refresh = () => setRevision((value) => value + 1);
    stream.addEventListener('report', refresh);
    stream.addEventListener('crowd', refresh);
    stream.addEventListener('sos', refresh);
    stream.addEventListener('lost', refresh);
    stream.addEventListener('queue', refresh);
    window.addEventListener('online', refresh);
    const timer = setInterval(refresh, 60_000);
    return () => {
      window.removeEventListener('online', refresh);
      stream.close();
      clearInterval(timer);
    };
  }, [lineId, ready]);

  const refreshAll = useCallback(() => {
    setRevision((value) => value + 1);
    loadMe();
  }, [loadMe]);
  const outbox = useOutbox(setMessage, refreshAll);

  // Only signed-in people see alerts, so a stranger cannot watch for who is in trouble.
  const signedIn = me !== null;
  useEffect(() => {
    if (!signedIn) return setAlerts([]);
    let current = true;
    api.sos(stationId).then((next) => current && setAlerts(next)).catch(() => undefined);
    return () => {
      current = false;
    };
  }, [signedIn, stationId, revision]);

  useEffect(() => {
    if (!message) return;
    const timer = setTimeout(() => setMessage(''), 6000);
    return () => clearTimeout(timer);
  }, [message]);

  const whereAmI = async (): Promise<Located> =>
    demo && atStation && station ? { position: { lat: station.lat, lon: station.lon, accuracyM: 20 } } : askLocation();
  const position = async (): Promise<Position | null> => {
    const found = await whereAmI();
    return 'position' in found ? found.position : null;
  };

  const pickLine = (id: string) => {
    if (id === lineId) return;
    setLineId(id);
    setReports(null);
    setLineReports([]);
    setWater(DRY);
  };

  const pickStation = (id: string) => {
    if (id === stationId) return;
    setStationId(id);
    setReports(null);
  };

  const findNearest = async () => {
    const here = await locate();
    if (!here) return setMessage('Turn on your location to find the nearest station.');
    const onThisLine = (item: Line) => (item.id === lineId ? 0 : 1);
    const [found] = [...lines]
      .sort((a, b) => onThisLine(a) - onThisLine(b))
      .flatMap((item) => item.stations.map((stop) => ({ line: item, stop, km: kmBetween(stop, here) })))
      .sort((a, b) => a.km - b.km);
    if (!found || found.km > 50) return setMessage('You are too far from the Mumbai network.');
    pickLine(found.line.id);
    pickStation(found.stop.id);
    setMessage(`Nearest station: ${found.stop.name}, about ${found.km.toFixed(1)} km away.`);
  };

  const startReport = () => setDialog(session.get() ? 'report' : 'sign-in');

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
        <strong className="brand"><Icon name="pulse" /> LocalPulse</strong>
        <button className="sos-button" onClick={() => setDialog('sos')}>SOS</button>
        {me ? (
          <button className="chip" onClick={() => setTab('profile')}><Icon name="shield" /> Trust {me.trustScore}</button>
        ) : session.get() ? (
          // The profile is not saved on the phone, so without network there is nothing to open.
          <span className="chip">Signed in</span>
        ) : (
          <button className="chip" disabled={!ready} onClick={() => setDialog('sign-in')}>Sign in</button>
        )}
      </header>

      {waking && navigator.onLine
        ? <p className="waking" role="status"><b>Waking up the server.</b> It sleeps when nobody uses it. This can take two minutes, and the page fills in by itself.</p>
        : <OfflineBar waiting={outbox.waiting} />}

      <SosBanner
        alerts={alerts}
        nameOf={(id) => lines.flatMap((item) => item.stations).find((item) => item.id === id)?.name ?? id}
        onRespond={(id, kind) => act(async () => {
          await api.respondSos(id, kind, kind === 'COMING' ? await position() : null);
          return kind === 'COMING' ? 'They can see that someone is coming.' : 'They can see that someone called 139.';
        })}
        onEnd={(id) => act(async () => {
          await api.endSos(id);
          return 'Alert ended.';
        })}
        moderator={me?.moderator ?? false}
      />

      {station && <PlatformAlert lineId={lineId} stationId={stationId} stationName={station.name} revision={revision} />}
      {lastTrain.due && <LastTrainBanner reminder={lastTrain.due} onClose={lastTrain.dismiss} />}

      <div className="layout" hidden={!ready}>
        <div className="place">
          <nav className="lines" aria-label="Line">
            {lines.map((item) => (
              <button
                key={item.id}
                aria-pressed={item.id === lineId}
                style={{ '--line': item.color } as React.CSSProperties}
                onClick={() => pickLine(item.id)}
              >
                {item.name}
              </button>
            ))}
          </nav>

          <div className="sign">
            <label>
              <span className="sr">Station</span>
              <span lang="mr">{station?.nameMr ?? '\u00a0'}</span>
              <select value={stationId} onChange={(event) => pickStation(event.target.value)}>
                {line && <StationOptions line={line} />}
              </select>
            </label>
            <button onClick={findNearest}><Icon name="near" /> Near me</button>
          </div>

          <Board departures={departures} forecasts={forecasts} onPick={(id) => { setTrain(id); setTab('trains'); }} />
          {line && <WaterCard water={water} stations={line.stations} onPick={pickStation} />}
          {line && <LineMap line={line} stationId={stationId} reports={lineReports} mayStop={water.mayStop} onPick={pickStation} />}

          {demo && (
            <label className="demo">
              <input type="checkbox" checked={atStation} onChange={(event) => setAtStation(event.target.checked)} />
              Demo: act as if I am at this station
            </label>
          )}
        </div>

        <main>
          {tab === 'reports' && line && station && (
            <Feed
              reports={reports}
              stations={line.stations}
              stationName={station.name}
              onReport={startReport}
              onVote={(id, stance) => act(async () => {
                const result = await api.vote(id, stance, await position());
                return result.mine?.counted ? 'Thanks. Your answer counts.' : notCounted(result);
              })}
              onEdit={setEditing}
              onDelete={(id) => act(async () => {
                await api.deleteReport(id);
                return 'Your report is deleted.';
              })}
            />
          )}
          {tab === 'trains' && line && station && (
            <Trains
              lineId={lineId}
              line={line}
              stationId={stationId}
              departures={departures}
              forecasts={forecasts}
              revision={revision}
              picked={train}
              onPick={setTrain}
              onReading={(serviceId, coach, inCoach, level) => act(async () => {
                const found = await whereAmI();
                if ('problem' in found) return NO_LOCATION[found.problem];
                await api.addCrowd({ serviceId, stationId, coach, inCoach, level, position: found.position });
                return `Thanks. Coach ${coach} updated.`;
              })}
            />
          )}
          {tab === 'station' && line && station && (
            <>
              <QueueCard
                key={stationId}
                station={station}
                revision={revision}
                signedIn={signedIn}
                onSignIn={() => setDialog('sign-in')}
                onLocate={whereAmI}
                onReading={(level, where) => act(async () => {
                  await api.addQueue(stationId, level, where);
                  return 'Thanks. Queue updated.';
                })}
              />
              <LastTrains line={line} station={station} reminder={lastTrain.reminder} onRemind={lastTrain.set} />
              <ReservedCoaches lineId={lineId} stationId={stationId} stationName={station.name} departures={departures} revision={revision} />
            </>
          )}
          {tab === 'lost' && line && station && (
            <Lost key={lineId} line={line} stationId={stationId} signedIn={signedIn} revision={revision} act={act}
              onSignIn={() => setDialog('sign-in')} />
          )}
          {tab === 'profile' && (
            <Profile
              me={me}
              stations={lines.flatMap((item) => item.stations)}
              revision={revision}
              act={act}
              onSignIn={() => setDialog('sign-in')}
              onSignOut={() => {
                session.clear();
                forgetSaved();
                setMe(null);
                setRevision((value) => value + 1);
              }}
            />
          )}
        </main>
      </div>

      <nav className="bar" aria-label="View">
        {TABS.map(([id, name, icon]) => (
          <button key={id} aria-pressed={tab === id} onClick={() => setTab(id)}><Icon name={icon} />{name}</button>
        ))}
        <button className="report-button" onClick={startReport}><Icon name="plus" />Report</button>
      </nav>

      {dialog === 'sign-in' && ready && (
        <SignIn
          guests={guests}
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            loadMe();
            setRevision((value) => value + 1);
          }}
        />
      )}
      {dialog === 'sos' && (
        <SosDialog
          departures={departures}
          signedIn={signedIn}
          open={alerts.some((alert) => alert.mine)}
          onSignIn={() => setDialog('sign-in')}
          onClose={() => setDialog(null)}
          onSend={(serviceId, coach) => act(async () => {
            const where = await position();
            if (!where) return 'Your location is off, so nobody was alerted. Call 139 now.';
            const alert = await api.raiseSos({ serviceId, coach, position: where });
            setAlerts((all) => [alert, ...all.filter((item) => item.id !== alert.id)]);
            setDialog(null);
            return 'People nearby with LocalPulse open can see your alert.';
          })}
        />
      )}
      {dialog === 'report' && station && (
        <ReportForm
          station={station}
          departures={departures}
          onStation={(id) => {
            const onLine = line?.stations.some((item) => item.id === id) ?? false;
            if (onLine) pickStation(id);
            return onLine;
          }}
          onClose={() => setDialog(null)}
          onSubmit={(body) => act(async () => {
            const report = { ...body, lineId, stationId, position: await position() };
            let result: Report;
            try {
              result = await api.submit(report);
            } catch (error) {
              if (error instanceof ApiError || !outbox.save(report)) throw error;
              setDialog(null);
              return 'No network. Your report is saved and is sent when the network is back.';
            }
            setDialog(null);
            return result.mine?.counted ? 'Report sent. Others can now confirm it.' : notCounted(result);
          })}
        />
      )}
      {editing && station && (
        <ReportForm
          editing={editing}
          station={line?.stations.find((item) => item.id === editing.stationId) ?? station}
          departures={editing.stationId === stationId ? departures : []}
          onStation={() => false}
          onClose={() => setEditing(null)}
          onSubmit={(body) => act(async () => {
            await api.editReport(editing.id, body);
            setEditing(null);
            return 'Your report is changed.';
          })}
        />
      )}
      <div className="toast" role="status">{message && <p>{message}</p>}</div>
    </>
  );
}
