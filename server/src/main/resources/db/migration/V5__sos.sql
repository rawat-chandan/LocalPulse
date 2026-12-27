-- An open call for help. Only the nearest station is kept, never the coordinates.
create table sos_alert (
    id         uuid primary key,
    user_id    uuid not null references app_user,
    station_id text not null references station,
    service_id text references service,
    coach      int check (coach between 1 and 15),
    created_at timestamptz not null,
    expires_at timestamptz not null,
    ended_at   timestamptz
);
-- One open alert per person, even when the button is sent twice at once.
create unique index sos_one_open on sos_alert (user_id) where ended_at is null;
create index sos_live on sos_alert (expires_at) where ended_at is null;

create table sos_response (
    alert_id   uuid not null references sos_alert,
    user_id    uuid not null references app_user,
    kind       text not null check (kind in ('COMING', 'CALLED')),
    created_at timestamptz not null,
    primary key (alert_id, user_id, kind)
);
