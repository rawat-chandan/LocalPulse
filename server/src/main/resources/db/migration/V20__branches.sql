-- The rest of the suburban network: Virar to Dahanu Road, Kalyan to Kasara and to Khopoli, Wadala Road to Goregaon.
-- Coordinates: github.com/datameet/railways, and Wikipedia for King's Circle and for Kelavli to Khopoli. Kilometres:
-- the public timetable on indiarailinfo.com, rounded there. Chikhloli is left out, because it is not open yet.
alter table station add column name_hi text;

insert into station (id, name, name_mr, name_hi, lat, lon) values
    ('vaitarna', 'Vaitarna', 'वैतरणा', 'वैतरणा', 19.5177, 72.8496),
    ('saphale', 'Saphale', 'सफाळे', 'सफाले', 19.5766, 72.8218),
    ('kelve-road', 'Kelve Road', 'केळवे रोड', 'केलवे रोड', 19.6246, 72.7908),
    ('palghar', 'Palghar', 'पालघर', 'पालघर', 19.698, 72.7725),
    ('umroli', 'Umroli', 'उमरोळी', 'उमरोली', 19.7544, 72.7603),
    ('boisar', 'Boisar', 'बोईसर', 'बोईसर', 19.7985, 72.7619),
    ('vangaon', 'Vangaon', 'वाणगाव', 'वाणगांव', 19.8828, 72.7632),
    ('dahanu-road', 'Dahanu Road', 'डहाणू रोड', 'डहाणू रोड', 19.9912, 72.7434),
    ('shahad', 'Shahad', 'शहाड', 'शहाड', 19.2447, 73.1586),
    ('ambivli', 'Ambivli', 'आंबिवली', 'आंबिवली', 19.2676, 73.1717),
    ('titwala', 'Titwala', 'टिटवाळा', 'टिटवाला', 19.2965, 73.2027),
    ('khadavli', 'Khadavli', 'खडवली', 'खडवली', 19.3562, 73.2187),
    ('vasind', 'Vasind', 'वाशिंद', 'वासिंद', 19.4064, 73.2677),
    ('asangaon', 'Asangaon', 'आसनगाव', 'आसनगांव', 19.4393, 73.3079),
    ('atgaon', 'Atgaon', 'आटगाव', 'आटगांव', 19.5032, 73.3277),
    ('thansit', 'Thansit', 'तानशेत', 'थानसित', 19.55, 73.3518),
    ('khardi', 'Khardi', 'खर्डी', 'खर्डी', 19.58, 73.3934),
    ('umbermali', 'Umbermali', 'उंबरमाळी', 'उम्बरमाली', 19.628, 73.4227),
    ('kasara', 'Kasara', 'कसारा', 'कसारा', 19.6472, 73.472),
    ('vithalwadi', 'Vithalwadi', 'विठ्ठलवाडी', 'विट्ठलवाड़ी', 19.2292, 73.1491),
    ('ulhasnagar', 'Ulhasnagar', 'उल्हासनगर', 'उल्हासनगर', 19.2182, 73.1635),
    ('ambernath', 'Ambernath', 'अंबरनाथ', 'अंबरनाथ', 19.2104, 73.1848),
    ('badlapur', 'Badlapur', 'बदलापूर', 'बदलापुर', 19.1664, 73.239),
    ('vangani', 'Vangani', 'वांगणी', 'वांगणी', 19.0943, 73.301),
    ('shelu', 'Shelu', 'शेलू', 'शेलू', 19.063, 73.3174),
    ('neral', 'Neral', 'नेरळ', 'नेरल', 19.0271, 73.319),
    ('bhivpuri-road', 'Bhivpuri Road', 'भिवपुरी रोड', 'भिवपुरी रोड', 18.9707, 73.3313),
    ('karjat', 'Karjat', 'कर्जत', 'कर्जत', 18.9112, 73.3207),
    ('palasdari', 'Palasdari', 'पळसदरी', 'पलसदरी', 18.8841, 73.3205),
    ('kelavli', 'Kelavli', 'केळवली', 'केलवली', 18.8458, 73.3189),
    ('dolavli', 'Dolavli', 'डोळवली', 'डोलवली', 18.8344, 73.32),
    ('lowjee', 'Lowjee', 'लौजी', 'लौजी', 18.81, 73.335),
    ('khopoli', 'Khopoli', 'खोपोली', 'खोपोली', 18.7896, 73.3448),
    ('kings-circle', 'King''s Circle', 'किंग्ज सर्कल', 'किंग्स सर्कल', 19.0267, 72.8553);

-- A line is one stretch from the city, and then its branches. Stations before the first fork have no branch. Two
-- stations are on one route when either has no branch, or both have the same.
alter table line_station add column branch text;
update line_station set branch = 'panvel' where line_id = 'harbour' and km > 9.3;

insert into line_station (line_id, station_id, seq, km, branch) values
    ('western', 'vaitarna', 30, 68, null),
    ('western', 'saphale', 31, 76, null),
    ('western', 'kelve-road', 32, 83, null),
    ('western', 'palghar', 33, 91, null),
    ('western', 'umroli', 34, 98, null),
    ('western', 'boisar', 35, 102, null),
    ('western', 'vangaon', 36, 112, null),
    ('western', 'dahanu-road', 37, 124, null),
    ('central', 'shahad', 27, 56.5, 'kasara'),
    ('central', 'ambivli', 28, 59.5, 'kasara'),
    ('central', 'titwala', 29, 63.5, 'kasara'),
    ('central', 'khadavli', 30, 71.5, 'kasara'),
    ('central', 'vasind', 31, 79.5, 'kasara'),
    ('central', 'asangaon', 32, 85.5, 'kasara'),
    ('central', 'atgaon', 33, 94.5, 'kasara'),
    ('central', 'thansit', 34, 100.5, 'kasara'),
    ('central', 'khardi', 35, 107.5, 'kasara'),
    ('central', 'umbermali', 36, 113.5, 'kasara'),
    ('central', 'kasara', 37, 120.5, 'kasara'),
    ('central', 'vithalwadi', 38, 55.5, 'khopoli'),
    ('central', 'ulhasnagar', 39, 57.5, 'khopoli'),
    ('central', 'ambernath', 40, 59.5, 'khopoli'),
    ('central', 'badlapur', 41, 67.5, 'khopoli'),
    ('central', 'vangani', 42, 78.5, 'khopoli'),
    ('central', 'shelu', 43, 82.5, 'khopoli'),
    ('central', 'neral', 44, 86.5, 'khopoli'),
    ('central', 'bhivpuri-road', 45, 92.5, 'khopoli'),
    ('central', 'karjat', 46, 99.5, 'khopoli'),
    ('central', 'palasdari', 47, 102.5, 'khopoli'),
    ('central', 'kelavli', 48, 107.5, 'khopoli'),
    ('central', 'dolavli', 49, 108.5, 'khopoli'),
    ('central', 'lowjee', 50, 111.5, 'khopoli'),
    ('central', 'khopoli', 51, 113.5, 'khopoli'),
    ('harbour', 'kings-circle', 26, 10.9, 'goregaon'),
    ('harbour', 'mahim', 27, 13, 'goregaon'),
    ('harbour', 'bandra', 28, 14.7, 'goregaon'),
    ('harbour', 'khar-road', 29, 16.4, 'goregaon'),
    ('harbour', 'santacruz', 30, 17.8, 'goregaon'),
    ('harbour', 'vile-parle', 31, 19.8, 'goregaon'),
    ('harbour', 'andheri', 32, 22, 'goregaon'),
    ('harbour', 'jogeshwari', 33, 23.9, 'goregaon'),
    ('harbour', 'ram-mandir', 34, 25.5, 'goregaon'),
    ('harbour', 'goregaon', 35, 27, 'goregaon');

-- SAMPLE DATA from here on, made like the earlier exits and trains.
insert into station_exit (station_id, id, name, coach)
select s.id, e.id, e.name, e.coach + (n % e.spread)
from (select id, row_number() over (order by id) as n from station where name_hi is not null) s
         cross join (values ('city', 'City end bridge', 1, 3),
                            ('middle', 'Middle bridge', 5, 4),
                            ('far', 'Far end bridge', 10, 3)) as e(id, name, coach, spread);

-- Trains to the far branches run fast on the busy part, like the real ones, and stop everywhere after it. The Goregaon
-- trains stop everywhere.
create temporary table route on commit drop as
select * from (values
    ('western', null,       'dahanu-road', 'D', true,  45, 285, 1305, 60, 1305),
    ('central', 'kasara',   'kasara',      'N', true,  45, 275, 1415, 60, 1355),
    ('central', 'khopoli',  'khopoli',     'S', true,  45, 305, 1385, 60, 1325),
    ('harbour', 'goregaon', 'goregaon',    'G', false, 33, 270, 1490, 20, 1430)
) as r(line_id, branch, far_end, letter, fast, km_per_hour, first, last_down, every, last_up);

create temporary table route_stop on commit drop as
select r.letter, s.station_id, s.km
from route r join line_station s on s.line_id = r.line_id and (s.branch is null or s.branch = r.branch)
where not r.fast
   or s.branch is not null
   or (r.line_id = 'western' and s.km > 60)
   or exists (select 1 from service_stop t join service v on v.id = t.service_id
              where v.line_id = r.line_id and v.id like '%-DOWN-F0430' and t.station_id = s.station_id);

create temporary table branch_departure on commit drop as
select r.*, d.direction, m.minute, (select max(km) from route_stop s where s.letter = r.letter) as length_km,
       (select station_id from line_station s where s.line_id = r.line_id order by seq limit 1) as city_end,
       upper(left(r.line_id, 1)) || '-' || d.direction || '-' || r.letter || lpad((m.minute / 60)::text, 2, '0')
           || lpad((m.minute % 60)::text, 2, '0') as service_id
from route r
         cross join (values ('UP'), ('DOWN')) as d(direction)
         cross join lateral generate_series(r.first, case d.direction when 'DOWN' then r.last_down else r.last_up end, r.every)
             as m(minute);

insert into service (id, line_id, direction, origin, destination, cars, fast)
select service_id, line_id, direction,
       case direction when 'DOWN' then city_end else far_end end,
       case direction when 'DOWN' then far_end else city_end end,
       12, fast
from branch_departure;

insert into service_stop (service_id, station_id, seq, minute)
select d.service_id, s.station_id,
       row_number() over (partition by d.service_id
           order by case d.direction when 'DOWN' then s.km else -s.km end),
       d.minute + round((case d.direction when 'DOWN' then s.km else d.length_km - s.km end) / d.km_per_hour * 60)
from branch_departure d
         join route_stop s on s.letter = d.letter;

-- Water on one branch says nothing about the other.
create or replace function water_before(line text, station text, moment timestamptz)
    returns table (level int, distance_km double precision)
    language sql stable
as $$
    select r.water_level, abs(at.km - here.km)
    from report r
             join line_station at on at.line_id = line and at.station_id = r.station_id
             join line_station here on here.line_id = line and here.station_id = station
    where r.type = 'WATERLOGGING' and r.status in ('VERIFIED', 'CLEARED')
      and (at.branch is null or here.branch is null or at.branch = here.branch)
      and r.settled_at < moment and r.expires_at > moment and (r.cleared_at is null or r.cleared_at > moment)
    order by r.water_level desc, abs(at.km - here.km) limit 1
$$;
