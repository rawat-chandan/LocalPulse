-- SAMPLE DATA. Generated fast trains, not the official timetable. They leave between the slow ones, every 20 minutes
-- from 04:30 to 21:50, skip the smaller stations and run at 45 km/h. The Harbour line has none.
alter table service add column fast boolean not null default false;

create temporary table fast_stop on commit drop as
select s.line_id, s.station_id, s.km
from line_station s
where (s.line_id = 'western' and (s.km >= 34 or s.station_id in ('churchgate', 'mumbai-central', 'dadar', 'bandra', 'andheri')))
   or (s.line_id = 'central' and s.station_id in
       ('csmt', 'byculla', 'dadar', 'kurla', 'ghatkopar', 'bhandup', 'mulund', 'thane', 'dombivli', 'kalyan'));

create temporary table fast_departure on commit drop as
select l.line_id, d.direction, m.minute, l.length_km,
       upper(left(l.line_id, 1)) || '-' || d.direction || '-F' || lpad((m.minute / 60)::text, 2, '0')
           || lpad((m.minute % 60)::text, 2, '0') as service_id,
       (select station_id from fast_stop s where s.line_id = l.line_id order by km limit 1)      as city_end,
       (select station_id from fast_stop s where s.line_id = l.line_id order by km desc limit 1) as far_end
from (select line_id, max(km) as length_km from fast_stop group by line_id) l
         cross join (values ('UP'), ('DOWN')) as d(direction)
         cross join generate_series(270, 1310, 20) as m(minute);

insert into service (id, line_id, direction, origin, destination, cars, fast)
select service_id, line_id, direction,
       case direction when 'DOWN' then city_end else far_end end,
       case direction when 'DOWN' then far_end else city_end end,
       12, true
from fast_departure;

insert into service_stop (service_id, station_id, seq, minute)
select d.service_id, s.station_id,
       row_number() over (partition by d.service_id
           order by case d.direction when 'DOWN' then s.km else -s.km end),
       d.minute + round((case d.direction when 'DOWN' then s.km else d.length_km - s.km end) / 45 * 60)
from fast_departure d
         join fast_stop s on s.line_id = d.line_id;
