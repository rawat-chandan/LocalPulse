-- SAMPLE DATA. No official list of coach positions was found, only signs painted on each platform. To use real
-- positions, replace the rows with a new migration.
--
-- Compartments that take up part of a coach. A whole ladies coach is in coach_layout instead.
create table reserved_compartment (
    cars  int  not null,
    coach int  not null,
    kind  text not null check (kind in ('DISABLED')),
    primary key (cars, coach, kind),
    foreign key (cars, coach) references coach_layout (cars, position)
);

insert into reserved_compartment (cars, coach, kind) values (12, 4, 'DISABLED'), (12, 9, 'DISABLED');
