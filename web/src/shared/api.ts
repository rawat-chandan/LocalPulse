import { sawAnswer, sawNoNetwork } from '../offline/status';

/** `branch` is null on the stretch that all trains of the line share. */
export type Station = { id: string; name: string; nameMr: string; lat: number; lon: number; branch: string | null };
export type Line = { id: string; name: string; color: string; stations: Station[] };
export type Departure = { serviceId: string; direction: 'UP' | 'DOWN'; destination: string; cars: number; fast: boolean; ac: boolean; minute: number };
export type Position = { lat: number; lon: number; accuracyM: number };
export type ReportType =
  | 'DELAY' | 'TRAIN_NOT_ARRIVED' | 'CANCELLED' | 'MEGA_BLOCK' | 'PLATFORM_ISSUE' | 'PLATFORM_CHANGE' | 'WATERLOGGING' | 'OTHER';
export type SpokenReport = {
  type: ReportType | null;
  delayMinutes: number | null;
  platform: number | null;
  waterLevel: number | null;
  stationId: string | null;
  denied: boolean;
};
export type LocationResult = 'NEAR' | 'NO_LOCATION' | 'LOW_ACCURACY' | 'TOO_FAR' | 'IMPOSSIBLE_TRAVEL';
export type Stance = 'CONFIRM' | 'DENY';
export type Report = {
  id: string;
  type: ReportType;
  stationId: string;
  serviceId: string | null;
  platform: number | null;
  delayMinutes: number | null;
  note: string | null;
  waterLevel: number | null;
  status: 'UNVERIFIED' | 'DISPUTED' | 'VERIFIED' | 'REJECTED' | 'CLEARED';
  credibility: number;
  confirmations: number;
  denials: number;
  suspicious: boolean;
  scheduleCheck: 'CONSISTENT' | 'CONTRADICTED' | 'NOT_APPLICABLE';
  createdAt: string;
  expiresAt: string;
  mine: { stance: Stance; counted: boolean; locationCheck: LocationResult } | null;
  train: { destination: string; due: number } | null;
  /** Set on your own reports only. */
  own: { canEdit: boolean; canDelete: boolean } | null;
};
export type Side = {
  trusted: number;
  trustedWeight: number;
  fresh: number;
  freshWeight: number;
  ignored: number;
  burst: boolean;
  moderator: boolean;
};
export type Explanation = {
  status: Report['status'];
  confirm: Side;
  deny: Side;
  onBoard: number;
  scheduleHalved: boolean;
  support: number;
  oppose: number;
  leadNeeded: number;
  trustedNeeded: number;
};
export type Coach = { position: number; kind: 'GENERAL' | 'LADIES' | 'FIRST'; level: number | null; readings: number; reliable: boolean };
export type TrainCrowd = { serviceId: string; destination: string; coaches: Coach[]; emptiest: number | null };
export type LostKind = 'LOST' | 'FOUND';
export type LostCategory = 'BAG' | 'PHONE' | 'WALLET' | 'DOCUMENTS' | 'KEYS' | 'UMBRELLA' | 'OTHER';
export type LostItem = {
  id: string;
  kind: LostKind;
  category: LostCategory;
  stationId: string;
  coach: number | null;
  happenedOn: string;
  description: string;
  createdAt: string;
  mine: boolean;
  messages: number;
  matches: number;
};
export type Chat = { id: string; messages: { mine: boolean; body: string; at: string }[] };
export type Suggestion = {
  coach: number;
  walk: number;
  level: number | null;
  crowdKnown: boolean;
  exits: { id: string; name: string; coach: number }[];
};
export type PlatformChange = {
  reportId: string;
  serviceId: string | null;
  destination: string | null;
  due: number | null;
  platform: number;
  confirmed: boolean;
  since: string;
};
export type AcTrain = {
  serviceId: string;
  direction: 'UP' | 'DOWN';
  destination: string;
  fast: boolean;
  minute: number;
  state: 'ON_TIME' | 'LATE' | 'CANCELLED' | 'UNKNOWN';
  late: number | null;
  /** Only when a destination was given. */
  arrives: number | null;
  seenAt: string | null;
  at: string | null;
};
export type JourneyOption = {
  serviceId: string;
  destination: string;
  fast: boolean;
  leaves: number;
  arrives: number;
  delay: number;
  source: 'REPORTS' | 'FORECAST' | 'TIMETABLE';
};
export type Queue = { level: number | null; readings: number; reliable: boolean; updatedAt: string | null };
export type ReservedKind = 'LADIES' | 'DISABLED';
export type PlatformGuide = {
  cars: number;
  cityEnd: string;
  farEnd: string;
  exits: { id: string; name: string; coach: number }[];
  spots: { kind: ReservedKind; coach: number; exit: string; walk: number }[];
};
export type Reason = 'PLACE' | 'TIME' | 'REPORTS' | 'RAIN' | 'WATER';
export type Forecast = { serviceId: string; minutes: number; upper: number; reasons: Record<Reason, number> };
export type Forecasts = {
  available: boolean;
  madeUp: boolean;
  modelError: number;
  baselineError: number;
  rainMm: number | null;
  trains: Forecast[];
};
export type LineWater = {
  spots: { reportId: string; stationId: string; level: number; confirmed: boolean; since: string }[];
  mayStop: string[];
};
export type BadgeId = 'FIRST_RIGHT' | 'FIVE_IN_A_ROW' | 'FAKE_SPOTTER' | 'LINE_REGULAR' | 'TEN_RIGHT' | 'FIFTY_RIGHT';
export type BadgeProgress = { badge: BadgeId; have: number; needed: number; earned: boolean };
export type Activity = {
  since: string;
  reports: number;
  confirmed: number;
  answers: number;
  coachUpdates: number;
  queueUpdates: number;
  lostPosts: number;
  sosAnswers: number;
  places: { stationId: string; reports: number }[];
};
/** `name` is null when they picked none. */
export type ReporterCard = { name: string | null; level: 'NEW' | 'TRUSTED' | 'MODERATOR'; badges: BadgeId[] };
export type Leaderboard = {
  days: number;
  rows: { rank: number; nickname: string; points: number; right: number; wrong: number; mine: boolean }[];
  nickname: string | null;
};
export type SosKind = 'COMING' | 'CALLED';
export type SosAlert = {
  id: string;
  stationId: string;
  destination: string | null;
  coach: number | null;
  coachKind: Coach['kind'] | null;
  createdAt: string;
  ended: boolean;
  coming: number;
  called: number;
  mine: boolean;
  iAmComing: boolean;
};
export type Me = {
  handle: string;
  /** The name they chose to show others, if any. */
  nickname: string | null;
  moderator: boolean;
  trustScore: number;
  established: boolean;
  history: { reportId: string; outcome: 'CORRECT' | 'WRONG'; amount: number; at: string; before: number; after: number; type: ReportType | null; stationId: string | null }[];
};

/** Empty when the API is on the same site as this page. */
export const API = import.meta.env.VITE_API_URL ?? '';

const TOKEN_KEY = 'localpulse.token';

export const session = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
};

export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

let guests = false;
let renewing: Promise<boolean> | null = null;

/**
 * The public demo deletes its accounts every two hours and whenever the server starts. A guest never typed anything to
 * sign in, so a new account is made for them without a question. Requests that fail together share one.
 */
function renewGuest(used: string): Promise<boolean> {
  if (session.get() !== used) return Promise.resolve(session.get() !== null);
  renewing ??= call<{ token: string }>('/api/auth/guest', {})
    .then(({ token }) => { session.set(token); return true; }, () => false)
    .finally(() => { renewing = null; });
  return renewing;
}

async function call<T>(path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  const token = session.get();
  if (token && !path.startsWith('/api/auth')) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const request = fetch(API + path, {
    method: body === undefined ? 'GET' : 'POST',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const response = await request.catch((error) => {
    sawNoNetwork();
    throw error;
  });
  sawAnswer(response);
  if (!response.ok) {
    if (response.status === 401 && guests && headers.Authorization && await renewGuest(token!)) return call(path, body);
    // Another request may have signed in again meanwhile. That session is good.
    if (response.status === 401 && session.get() === token) session.clear();
    const problem = await response.json().catch(() => null);
    throw new ApiError(
      response.status,
      response.status === 401 ? 'Please sign in again.' : problem?.detail ?? 'Something went wrong. Please try again.',
    );
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export const api = {
  config: async () => {
    const config = await call<{ demo: boolean; guests: boolean }>('/api/config');
    guests = config.guests;
    return config;
  },
  lines: () => call<Line[]>('/api/lines'),
  departures: (line: string, station: string) => call<Departure[]>(`/api/stations/${station}/departures?line=${line}`),
  lastTrains: (line: string, station: string) => call<Departure[]>(`/api/stations/${station}/last-trains?line=${line}`),
  delays: (line: string, station: string) => call<Forecasts>(`/api/stations/${station}/delays?line=${line}`),
  water: (line: string) => call<LineWater>(`/api/lines/${line}/water`),
  reports: (line: string, station: string) => call<Report[]>(`/api/reports?line=${line}&station=${station}`),
  lineReports: (line: string) => call<Report[]>(`/api/reports?line=${line}`),
  reporter: (id: string) => call<ReporterCard>(`/api/reports/${id}/reporter`),
  why: (id: string) => call<Explanation>(`/api/reports/${id}/why`),
  draft: (text: string) => call<SpokenReport>('/api/reports/draft', { text }),
  submit: (body: object) => call<Report>('/api/reports', body),
  editReport: (id: string, body: object) => call<Report>(`/api/reports/${id}/edit`, body),
  deleteReport: (id: string) => call<void>(`/api/reports/${id}/delete`, {}),
  vote: (id: string, stance: Stance, position: Position | null) =>
    call<Report>(`/api/reports/${id}/votes`, { stance, position }),
  crowd: (train: string) => call<TrainCrowd>(`/api/trains/${train}/crowd`),
  suggest: (train: string, from: string, to: string, exit: string | null, kind: Coach['kind']) =>
    call<Suggestion>(`/api/trains/${train}/coach?${new URLSearchParams({ from, to, kind, ...(exit && { exit }) })}`),
  reservedCoaches: (line: string, station: string) => call<PlatformGuide>(`/api/stations/${station}/reserved-coaches?line=${line}`),
  queue: (station: string) => call<Queue>(`/api/stations/${station}/queue`),
  addQueue: (station: string, level: number, position: Position) => call<Queue>(`/api/stations/${station}/queue`, { level, position }),
  journeys: (line: string, from: string, to: string) => call<JourneyOption[]>(`/api/journeys?${new URLSearchParams({ line, from, to })}`),
  acTrains: (line: string, station: string, to?: string) =>
    call<AcTrain[]>(`/api/stations/${station}/ac-trains?${new URLSearchParams({ line, ...(to && { to }) })}`),
  platformChanges: (line: string, station: string) => call<PlatformChange[]>(`/api/stations/${station}/platform-changes?line=${line}`),
  addCrowd: (body: object) => call<TrainCrowd>('/api/crowd', body),
  requestOtp: (phone: string) => call<{ sent: boolean; demoCode?: string }>('/api/auth/otp', { phone }),
  guest: () => call<{ token: string }>('/api/auth/guest', {}),
  verifyOtp: (phone: string, code: string) => call<{ token: string }>('/api/auth/verify', { phone, code }),
  myReports: () => call<Report[]>('/api/me/reports'),
  activity: () => call<Activity>('/api/me/activity'),
  badges: () => call<BadgeProgress[]>('/api/me/badges'),
  leaderboard: () => call<Leaderboard>('/api/leaderboard'),
  setNickname: (nickname: string | null) => call<Leaderboard>('/api/me/nickname', { nickname }),
  lost: (line: string) => call<LostItem[]>(`/api/lost?line=${line}`),
  postLost: (body: object) => call<LostItem>('/api/lost', body),
  returned: (id: string) => call<void>(`/api/lost/${id}/returned`, {}),
  chats: (id: string) => call<Chat[]>(`/api/lost/${id}/chats`),
  write: (id: string, body: string, chatId: string | null) => call<Chat[]>(`/api/lost/${id}/messages`, { body, chatId }),
  sos: (station: string) => call<SosAlert[]>(`/api/sos?station=${station}`),
  raiseSos: (body: object) => call<SosAlert>('/api/sos', body),
  respondSos: (id: string, kind: SosKind, position: Position | null) =>
    call<SosAlert>(`/api/sos/${id}/responses`, { kind, position }),
  endSos: (id: string) => call<SosAlert>(`/api/sos/${id}/end`, {}),
  me: () => call<Me>('/api/me'),
};

export type Located = { position: Position } | { problem: 'DENIED' | 'NOT_FOUND' };

/** Asks for the location. The browser shows its question the first time. */
export function askLocation(): Promise<Located> {
  return new Promise((resolve) => {
    if (!navigator.geolocation) return resolve({ problem: 'NOT_FOUND' });
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve({ position: { lat: coords.latitude, lon: coords.longitude, accuracyM: coords.accuracy } }),
      (error) => resolve({ problem: error.code === error.PERMISSION_DENIED ? 'DENIED' : 'NOT_FOUND' }),
      { enableHighAccuracy: true, timeout: 10_000, maximumAge: 30_000 },
    );
  });
}

/** Resolves to null when the user says no or the phone cannot tell. The server then does not count the report. */
export async function locate(): Promise<Position | null> {
  const found = await askLocation();
  return 'position' in found ? found.position : null;
}

/** One degree of longitude is shorter than one of latitude, by cos(19°) in Mumbai. */
export const kmBetween = (a: { lat: number; lon: number }, b: { lat: number; lon: number }) =>
  Math.hypot(a.lat - b.lat, (a.lon - b.lon) * 0.945) * 111;
