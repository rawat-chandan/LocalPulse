create table queue_reading (
    id          uuid primary key,
    user_id     uuid not null references app_user,
    station_id  text not null references station,
    level       int  not null check (level between 1 and 4),
    weight      double precision not null,
    established boolean not null,
    created_at  timestamptz not null
);

create index queue_reading_recent on queue_reading (station_id, created_at);
create index queue_reading_user on queue_reading (user_id, created_at);
