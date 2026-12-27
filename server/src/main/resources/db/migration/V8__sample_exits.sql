-- SAMPLE DATA. These exits are generated, not surveyed. To use real ones, replace the rows with a new migration.
--
-- coach is the coach of a 12-car train that stops beside the exit, counted from the city end. Mumbai rakes
-- shuttle without turning round, so the same coach stays at the city end in both directions.
create table station_exit (
    station_id text not null references station,
    id         text not null,
    name       text not null,
    coach      int  not null check (coach between 1 and 12),
    primary key (station_id, id)
);

insert into station_exit (station_id, id, name, coach)
select s.id, e.id, e.name, e.coach + (n % e.spread)
from (select id, row_number() over (order by id) as n from station) s
         cross join (values ('city', 'City end bridge', 1, 3),
                            ('middle', 'Middle bridge', 5, 4),
                            ('far', 'Far end bridge', 10, 3)) as e(id, name, coach, spread);
