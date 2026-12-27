import { useSavedAt } from './status';

const time = (date: string) => new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', hour: 'numeric', minute: '2-digit' }).format(new Date(date));

export function OfflineBar({ waiting }: { waiting: number }) {
  const savedAt = useSavedAt();
  if (!savedAt && waiting === 0) return null;
  return (
    <p className="offline" role="status">
      {savedAt && <b>No network. {savedAt === 'unknown' ? 'This may be old.' : `Showing updates from ${time(savedAt)}.`}</b>}
      {waiting > 0 && <span>{waiting === 1 ? '1 report waits' : `${waiting} reports wait`} on this phone and {waiting === 1 ? 'is' : 'are'} sent when the network is back.</span>}
    </p>
  );
}
