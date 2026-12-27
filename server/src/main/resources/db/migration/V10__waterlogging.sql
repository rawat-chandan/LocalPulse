-- 1 beside the tracks, 2 on the tracks, 3 trains cannot pass
alter table report add column water_level int check (water_level between 1 and 3);
alter table report add column cleared_at timestamptz;

-- The worst confirmed water on a line at a moment, and how far it is from a station. Water at a station that two
-- lines share counts for both. Used for live forecasts and for training, like delay_reports_before.
create function water_before(line text, station text, moment timestamptz)
    returns table (level int, distance_km double precision)
    language sql stable
as $$
    select r.water_level, abs(at.km - here.km)
    from report r
             join line_station at on at.line_id = line and at.station_id = r.station_id
             join line_station here on here.line_id = line and here.station_id = station
    where r.type = 'WATERLOGGING' and r.status in ('VERIFIED', 'CLEARED')
      and r.settled_at < moment and r.expires_at > moment and (r.cleared_at is null or r.cleared_at > moment)
    order by r.water_level desc, abs(at.km - here.km) limit 1
$$;

create or replace view delay_observation as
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
), placed as (
    select o.*, v.line_id, ls.km, v.direction, t.minute,
           least(o.observed_at, (o.service_date + make_interval(mins => t.minute)) at time zone 'Asia/Kolkata') as as_of
    from (select * from observed union all select * from stated) o
             join service v on v.id = o.service_id
             join service_stop t on t.service_id = o.service_id and t.station_id = o.station_id
             join line_station ls on ls.line_id = v.line_id and ls.station_id = o.station_id
)
select p.service_date, p.observed_at, p.line_id, p.km, p.direction = 'UP' as towards_city, p.minute,
       coalesce(p.stated, greatest(0, p.seen_minute - p.minute))::double precision as delay,
       recent.weight as report_weight, recent.minutes as report_minutes,
       coalesce(water.level, 0) as water_level, water.distance_km as water_km
from placed p
         cross join lateral delay_reports_before(p.line_id, p.as_of) recent
         left join lateral water_before(p.line_id, p.station_id, p.as_of) water on true;
