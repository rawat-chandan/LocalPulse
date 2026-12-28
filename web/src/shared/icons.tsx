import type { ReactNode } from 'react';
import type { ReportType } from './api';

const PATHS = {
  delay: <><circle cx="12" cy="12" r="8.5" /><path d="M12 7v5.5l3.5 2" /></>,
  missing: <><path d="M6 16V7a3 3 0 0 1 3-3h6a3 3 0 0 1 3 3v9M8 20l1.5-2M16 20l-1.5-2" strokeDasharray="3 2.5" /><path d="M10.3 8.6a1.8 1.8 0 1 1 2.6 1.7c-.6.3-.9.7-.9 1.3M12 14.4v.1" /></>,
  cancelled: <><circle cx="12" cy="12" r="8.5" /><path d="m6 6 12 12" /></>,
  block: <><path d="M4 9h16v6H4zM7 15v5M17 15v5M7 9V6M17 9V6" /><path d="m8 15 4-6M13 15l4-6" /></>,
  platform: <><path d="M3 17h18M5 17v3M19 17v3" /><path d="M12 4 7.5 13h9zM12 8v2" /></>,
  swap: <path d="M4 8h14l-3.5-3.5M20 16H6l3.5 3.5" />,
  other: <path d="M5 5h14v10h-7l-4 4v-4H5zM9 10h.1M12 10h.1M15 10h.1" />,
  pulse: <path d="M2 12h4l3-7 5 14 3-7h5" />,
  train: <><rect x="6" y="3.5" width="12" height="13" rx="3" /><path d="M6 10.5h12M9 13.8h.1M15 13.8h.1M9 16.5 7 20.5M15 16.5l2 4" /></>,
  person: <><circle cx="12" cy="8" r="4" /><path d="M4.5 20.5c.6-4 3.6-6 7.5-6s6.9 2 7.5 6" /></>,
  shield: <><path d="M12 3.5 19 6v5.5c0 4.3-2.9 7.6-7 9-4.1-1.4-7-4.7-7-9V6z" /><path d="m9 12 2.2 2.2L15.2 10" /></>,
  plus: <path d="M12 5v14M5 12h14" />,
  near: <><circle cx="12" cy="12" r="6" /><path d="M12 2.5V6M12 18v3.5M2.5 12H6M18 12h3.5" /></>,
  bag: <><rect x="4" y="8" width="16" height="12" rx="2.5" /><path d="M9 8V6a2 2 0 0 1 2-2h2a2 2 0 0 1 2 2v2M4 13h16" /></>,
  flag: <path d="M6 21V4M6 5h11l-2.5 4L17 13H6" />,
  bolt: <path d="M13 3 5.5 13.5H11L10 21l7.5-10.5H12z" />,
  mask: <><path d="M4 7c5-2 11-2 16 0 0 7-3 11.5-8 13C7 18.5 4 14 4 7z" /><path d="M8 11h2.5M13.5 11H16M9 16c2-1.3 4-1.3 6 0" /></>,
  star: <path d="m12 3.5 2.600 5.400 5.900.8-4.3 4.100 1.100 5.900L12 16.800l-5.3 2.900 1.100-5.900-4.3-4.100 5.900-.8z" />,
  crown: <path d="M4 18h16M4.5 15 3.5 7l5 3.5L12 5l3.5 5.5 5-3.5-1 8z" />,
  exit: <path d="M4 20h4v-4h4v-4h4V8h4M14 4h6v6" />,
  water: <path d="M12 3.5c3 3.700 4.5 6 4.5 8a4.5 4.5 0 0 1-9 0c0-2 1.5-4.300 4.5-8zM3 20c1.5-1.300 3-1.300 4.5 0s3 1.300 4.5 0 3-1.300 4.5 0 3 1.300 4.5 0" />,
  mic: <><rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3" /></>,
  sign: <><path d="M12 21v-7M12 6V3" /><path d="M5 6h11l3 4-3 4H5z" /></>,
  moon: <path d="M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z" />,
  phone: <path d="M6.5 4h3l1.5 4-2 1.5a11 11 0 0 0 5.5 5.5L16 13l4 1.5v3a2 2 0 0 1-2.2 2A16 16 0 0 1 4.5 6.2 2 2 0 0 1 6.5 4z" />,
  close: <path d="m6 6 12 12M18 6 6 18" />,
  yes: <path d="m5 12.5 4.5 4.5L19 7.5" />,
  no: <path d="m7 7 10 10M17 7 7 17" />,
};

export type IconName = keyof typeof PATHS;

export const TYPE_ICON: Record<ReportType, IconName> = {
  DELAY: 'delay',
  TRAIN_NOT_ARRIVED: 'missing',
  CANCELLED: 'cancelled',
  MEGA_BLOCK: 'block',
  WATERLOGGING: 'water',
  PLATFORM_ISSUE: 'platform',
  PLATFORM_CHANGE: 'swap',
  OTHER: 'other',
};

export function Icon({ name }: { name: IconName }) {
  const shape: ReactNode = PATHS[name];
  return (
    <svg className="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{shape}</svg>
  );
}
