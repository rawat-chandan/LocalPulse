import type { Forecasts, Reason } from '../shared/api';

const REASONS: Record<Reason, string> = {
  TIME: 'Time and day',
  RAIN: 'Rain',
  WATER: 'Water on the line',
  REPORTS: 'Reports in the last 15 min',
  PLACE: 'Line and station',
};
/** Below this a reason changes nothing a commuter would notice. */
const NOTICEABLE = 0.3;

export function DelayCard({ forecasts, serviceId }: { forecasts: Forecasts; serviceId: string }) {
  const forecast = forecasts.trains.find((train) => train.serviceId === serviceId);
  if (!forecast) return null;
  const reasons = (Object.entries(forecast.reasons) as [Reason, number][])
    .filter(([, minutes]) => Math.abs(minutes) >= NOTICEABLE)
    .sort(([, a], [, b]) => Math.abs(b) - Math.abs(a));
  const longest = Math.max(...reasons.map(([, minutes]) => Math.abs(minutes)), 1);

  return (
    <section className="delay" aria-label="Delay forecast">
      <h2>{forecast.minutes === 0 ? 'Likely on time' : `Likely ${forecast.minutes} min late`}</h2>
      <p>8 of 10 trains like this stay under {forecast.upper} min.</p>
      {forecasts.madeUp && (
        <p className="warning"><b>Sample forecast.</b> The model has only learned from made-up data. Do not plan your trip by it.</p>
      )}
      <details>
        <summary>Why?</summary>
        <ul className="reasons">
          {reasons.map(([reason, minutes]) => (
            <li key={reason}>
              <span>{REASONS[reason]}</span>
              <i className={minutes > 0 ? 'more' : 'less'} style={{ width: `${(Math.abs(minutes) / longest) * 100}%` }} />
              <b>{minutes > 0 ? '+' : '−'}{Math.abs(minutes).toFixed(1)} min</b>
            </li>
          ))}
        </ul>
        <p className="meta">
          Compared with an average train.
          {forecasts.rainMm === null ? ' Rain is not known right now.' : ` Rain this hour: ${forecasts.rainMm} mm.`} Rain data by Open-Meteo.com. On {forecasts.madeUp ? 'made-up ' : ''}days it had not seen, the model missed by {forecasts.modelError} min
          on average. Assuming the usual delay for that hour missed by {forecasts.baselineError} min.
        </p>
      </details>
    </section>
  );
}
