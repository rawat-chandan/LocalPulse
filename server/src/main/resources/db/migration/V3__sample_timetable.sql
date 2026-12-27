-- SAMPLE DATA. This is a generated all-stops timetable, not the official railway one.
-- Trains leave both ends of each line every 20 minutes from 04:20 to 22:00 at 33 km/h.
-- To use real data, replace the rows in service and service_stop with a new migration.

-- Approximate 12-car layout. Real rakes vary by line and unit, and some coaches are split.
insert into coach_layout (cars, position, kind) values
    (12, 1, 'GENERAL'), (12, 2, 'LADIES'), (12, 3, 'FIRST'), (12, 4, 'GENERAL'),
    (12, 5, 'GENERAL'), (12, 6, 'GENERAL'), (12, 7, 'GENERAL'), (12, 8, 'LADIES'),
    (12, 9, 'FIRST'), (12, 10, 'GENERAL'), (12, 11, 'LADIES'), (12, 12, 'GENERAL');

create temporary table departure on commit drop as
select l.id as line_id, d.direction, m.minute,
       upper(left(l.id, 1)) || '-' || d.direction || '-' || lpad((m.minute / 60)::text, 2, '0')
           || lpad((m.minute % 60)::text, 2, '0') as service_id,
       (select station_id from line_station s where s.line_id = l.id order by seq limit 1)      as city_end,
       (select station_id from line_station s where s.line_id = l.id order by seq desc limit 1) as far_end,
       (select max(km) from line_station s where s.line_id = l.id)                              as length_km
from line l
         cross join (values ('UP'), ('DOWN')) as d(direction)
         cross join generate_series(260, 1320, 20) as m(minute);

-- UP runs towards the city end, DOWN runs away from it.
insert into service (id, line_id, direction, origin, destination, cars)
select service_id, line_id, direction,
       case direction when 'DOWN' then city_end else far_end end,
       case direction when 'DOWN' then far_end else city_end end,
       12
from departure;

insert into service_stop (service_id, station_id, seq, minute)
select d.service_id, s.station_id,
       row_number() over (partition by d.service_id
           order by case d.direction when 'DOWN' then s.km else -s.km end),
       d.minute + round((case d.direction when 'DOWN' then s.km else d.length_km - s.km end) / 33 * 60)
from departure d
         join line_station s on s.line_id = d.line_id;
