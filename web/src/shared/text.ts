import type { LocationResult, LostCategory, Report, ReportType } from './api';

export const REPORT_TYPES: Record<ReportType, string> = {
  DELAY: 'Delay',
  TRAIN_NOT_ARRIVED: 'Train never came',
  CANCELLED: 'Train cancelled',
  MEGA_BLOCK: 'Mega block',
  WATERLOGGING: 'Water on the tracks',
  PLATFORM_ISSUE: 'Problem on a platform',
  PLATFORM_CHANGE: 'Platform changed',
  OTHER: 'Something else',
};

export const STATUS: Record<Report['status'], string> = {
  UNVERIFIED: 'Unconfirmed',
  DISPUTED: 'Commuters disagree',
  VERIFIED: 'Confirmed',
  REJECTED: 'Rejected as false',
  CLEARED: 'Over',
};

export const CATEGORIES: Record<LostCategory, string> = {
  BAG: 'Bag',
  PHONE: 'Phone',
  WALLET: 'Wallet',
  DOCUMENTS: 'Documents',
  KEYS: 'Keys',
  UMBRELLA: 'Umbrella',
  OTHER: 'Other',
};

export const LEVELS = ['Seats free', 'Room to stand', 'Packed', 'Cannot board'];

export const WATER_LEVELS = ['Water beside the tracks', 'Water on the tracks', 'Trains cannot pass'];

/** Why an answer adds nothing. Shown right after sending it, and on the card. */
export const NOT_COUNTED: Record<LocationResult, string> = {
  NEAR: '',
  NO_LOCATION: 'Your location is off, so this is marked less credible.',
  LOW_ACCURACY: 'Your phone is not sure where you are, so this is marked less credible.',
  TOO_FAR: 'You are far from this station, so this is marked less credible.',
  IMPOSSIBLE_TRAVEL: 'A short while ago you answered at a station far from here, so this is marked less credible.',
};

export const NO_LOCATION = {
  DENIED: 'Your location is blocked. It is needed to check that you are really at the station, so nobody can send false reports from home. Allow location for this site in your browser settings, then try again.',
  NOT_FOUND: 'Your phone could not find your location. It is needed to check that you are really at the station. Turn on GPS and try again.',
};

export function clock(minute: number) {
  const hour = Math.floor(minute / 60) % 24;
  return `${hour % 12 || 12}:${String(minute % 60).padStart(2, '0')} ${hour < 12 ? 'am' : 'pm'}`;
}

/** The timetable's day ends at three at night, so the 12:40 am train is the last one of the evening before. */
const DAY_ENDS_MIN = 180;

/** Minutes of the timetable's day in Mumbai, whatever time zone the phone is in. 12:40 am is 1480. */
export function mumbaiMinute() {
  const [hour, minute] = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).format(new Date()).split(':').map(Number);
  const now = hour * 60 + minute;
  return now < DAY_ENDS_MIN ? now + 1440 : now;
}

/** Today in Mumbai as yyyy-mm-dd, moved back by some days. */
export function mumbaiDay(daysAgo = 0) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(Date.now() - daysAgo * 86_400_000);
}

/** The timetable's day as yyyy-mm-dd. */
export const serviceDay = () => mumbaiDay(mumbaiMinute() >= 1440 ? 1 : 0);

export function ago(iso: string) {
  const minutes = Math.max(0, Math.round((Date.now() - Date.parse(iso)) / 60_000));
  if (minutes < 1) return 'just now';
  if (minutes < 60) return `${minutes} min ago`;
  return minutes < 2880 ? `${Math.floor(minutes / 60)} h ago` : `${Math.floor(minutes / 1440)} days ago`;
}

/** "10:17 pm to Virar: platform changed to 2" */
export function title(report: Report) {
  const what = claim(report);
  return report.train ? `${clock(report.train.due)} to ${report.train.destination}: ${what[0].toLowerCase()}${what.slice(1)}` : what;
}

function claim(report: Report) {
  const name = REPORT_TYPES[report.type];
  if (report.type === 'PLATFORM_ISSUE') return `Problem on platform ${report.platform}`;
  if (report.type === 'PLATFORM_CHANGE' && report.platform) return `Platform changed to ${report.platform}`;
  if (report.type === 'DELAY' && report.delayMinutes) return `Delay of about ${report.delayMinutes} min`;
  if (report.type === 'WATERLOGGING' && report.waterLevel) return WATER_LEVELS[report.waterLevel - 1];
  return name;
}
