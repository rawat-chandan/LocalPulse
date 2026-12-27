-- What commuters on a line said about delays in the 15 minutes before a moment. The app uses it for live
-- forecasts and the training view uses it for past ones, so the model sees the same thing in both.
-- New accounts share the same 0.3 cap as when a report is settled, and bursts count for nothing.
create function delay_reports_before(line text, moment timestamptz)
    returns table (weight double precision, minutes double precision)
    language sql stable
as $$
    select coalesce(sum(e.weight) filter (where e.established), 0)
               + least(0.3, coalesce(sum(e.weight) filter (where not e.established), 0)),
           sum(e.weight * r.delay_minutes) filter (where e.established and r.delay_minutes is not null)
               / nullif(sum(e.weight) filter (where e.established and r.delay_minutes is not null), 0)
    from evidence e join report r on r.id = e.report_id
    where r.line_id = line and r.type in ('DELAY', 'TRAIN_NOT_ARRIVED', 'CANCELLED')
      and e.stance = 'CONFIRM' and e.location_check = 'NEAR' and not r.confirm_burst
      and e.created_at >= moment - interval '15 minutes' and e.created_at < moment
$$;
create index evidence_recent on evidence (created_at);

-- How late trains really were, for training the delay model. Two sources:
-- 1. The first trusted crowd reading on a train at a station: it was there at that minute. These include trains
--    that were on time. Learning from delay reports alone would teach the model that every train is late.
-- 2. Confirmed delay reports about one train, for the minutes they state.
create view delay_observation as
with observed as (
    select distinct on (c.service_id, c.service_date, c.station_id)
           c.service_id, c.station_id, c.service_date, c.created_at as observed_at,
           extract(epoch from (c.created_at at time zone 'Asia/Kolkata') - c.service_date) / 60 as seen_minute,
           null::int as stated
    from crowd_reading c where c.established
    order by c.service_id, c.service_date, c.station_id, c.created_at
), stated as (
    select r.service_id, r.station_id, (r.created_at at time zone 'Asia/Kolkata')::date as service_date,
           r.created_at as observed_at, null::numeric as seen_minute, r.delay_minutes as stated
    from report r
    where r.type = 'DELAY' and r.status in ('VERIFIED', 'CLEARED') and r.service_id is not null
      and r.delay_minutes is not null
)
select o.service_date, o.observed_at, v.line_id, ls.km, v.direction = 'UP' as towards_city, t.minute,
       coalesce(o.stated, greatest(0, o.seen_minute - t.minute))::double precision as delay,
       recent.weight as report_weight, recent.minutes as report_minutes
from (select * from observed union all select * from stated) o
         join service v on v.id = o.service_id
         join service_stop t on t.service_id = o.service_id and t.station_id = o.station_id
         join line_station ls on ls.line_id = v.line_id and ls.station_id = o.station_id
         -- As of when the train was due, or when the report was made if that was earlier. Nothing said later may leak in.
         cross join lateral delay_reports_before(v.line_id,
             least(o.observed_at, (o.service_date + make_interval(mins => t.minute)) at time zone 'Asia/Kolkata')) recent;
