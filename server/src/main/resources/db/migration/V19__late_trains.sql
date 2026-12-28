-- SAMPLE DATA. The generated timetable stopped at 22:00, hours before the real one. These trains carry on in the same
-- way until 01:00 from the city and 23:40 towards it. Minutes keep counting after midnight, so 01:00 is 1500.
create temporary table late_departure on commit drop as
select l.id as line_id, d.direction, k.fast, m.minute, case when k.fast then 45 else 33 end as km_per_hour,
       upper(left(l.id, 1)) || '-' || d.direction || case when k.fast then '-F' else '-' end
           || lpad((m.minute / 60)::text, 2, '0') || lpad((m.minute % 60)::text, 2, '0') as service_id,
       (select station_id from line_station s where s.line_id = l.id order by seq limit 1)      as city_end,
       (select station_id from line_station s where s.line_id = l.id order by seq desc limit 1) as far_end,
       (select max(km) from line_station s where s.line_id = l.id)                              as length_km
from line l
         cross join (values ('UP', 1420), ('DOWN', 1500)) as d(direction, until)
         cross join (values (false, 1340), (true, 1330)) as k(fast, start)
         cross join lateral generate_series(k.start, d.until, 20) as m(minute)
where not k.fast or l.id <> 'harbour';

insert into service (id, line_id, direction, origin, destination, cars, fast, ac)
select service_id, line_id, direction,
       case direction when 'DOWN' then city_end else far_end end,
       case direction when 'DOWN' then far_end else city_end end,
       12, fast, not fast and minute % 60 = 0
from late_departure;

-- Fast trains stop where the earlier fast trains of their line stop.
insert into service_stop (service_id, station_id, seq, minute)
select d.service_id, s.station_id,
       row_number() over (partition by d.service_id
           order by case d.direction when 'DOWN' then s.km else -s.km end),
       d.minute + round((case d.direction when 'DOWN' then s.km else d.length_km - s.km end) / d.km_per_hour * 60)
from late_departure d
         join line_station s on s.line_id = d.line_id
where not d.fast or exists (select 1 from service_stop t join service v on v.id = t.service_id
                            where v.line_id = d.line_id and v.fast and v.direction = 'DOWN' and v.id like '%-F0430'
                              and t.station_id = s.station_id);

-- A report at 00:30 is about a train of the evening before, so the timetable's day changes at three at night.
create or replace view delay_observation as
with observed as (
    select distinct on (c.service_id, c.service_date, c.station_id)
           c.service_id, c.station_id, c.service_date, c.created_at as observed_at,
           extract(epoch from (c.created_at at time zone 'Asia/Kolkata') - c.service_date) / 60 as seen_minute,
           null::int as stated
    from crowd_reading c where c.established
    order by c.service_id, c.service_date, c.station_id, c.created_at
), stated as (
    select r.service_id, r.station_id, ((r.created_at at time zone 'Asia/Kolkata') - interval '3 hours')::date as service_date,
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
