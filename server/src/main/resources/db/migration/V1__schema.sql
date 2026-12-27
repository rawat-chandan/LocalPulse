create table line (
    id    text primary key,
    name  text not null,
    color text not null,
    seq   int  not null
);

create table station (
    id   text primary key,
    name text not null,
    lat  double precision not null,
    lon  double precision not null
);

create table line_station (
    line_id    text not null references line,
    station_id text not null references station,
    seq        int  not null,
    km         double precision not null,
    primary key (line_id, station_id)
);

create table coach_layout (
    cars     int  not null,
    position int  not null,
    kind     text not null,
    primary key (cars, position)
);

create table service (
    id          text primary key,
    line_id     text not null references line,
    direction   text not null check (direction in ('UP', 'DOWN')),
    origin      text not null references station,
    destination text not null references station,
    cars        int  not null
);

-- minute is minutes after midnight, Mumbai time
create table service_stop (
    service_id text not null references service,
    station_id text not null references station,
    seq        int  not null,
    minute     int  not null,
    primary key (service_id, station_id)
);
create index service_stop_by_station on service_stop (station_id, minute);

create table app_user (
    id         uuid primary key,
    phone_hash text not null unique,
    handle     text not null unique,
    role       text not null check (role in ('COMMUTER', 'MODERATOR')),
    created_at timestamptz not null
);

create table trust_profile (
    user_id    uuid primary key references app_user,
    correct    double precision not null,
    wrong      double precision not null,
    updated_at timestamptz not null
);

-- Append-only history: every change to a trust score can be explained from here.
create table trust_event (
    id         uuid primary key,
    user_id    uuid not null references app_user,
    report_id  uuid not null,
    outcome    text not null check (outcome in ('CORRECT', 'WRONG')),
    amount     double precision not null,
    created_at timestamptz not null,
    unique (user_id, report_id)
);
create index trust_event_by_user on trust_event (user_id, created_at desc);

create table report (
    id             uuid primary key,
    type           text not null,
    line_id        text not null references line,
    station_id     text not null references station,
    service_id     text references service,
    platform       int check (platform between 1 and 20),
    delay_minutes  int check (delay_minutes between 1 and 240),
    note           text check (length(note) <= 280),
    claim_key      text not null,
    status         text not null,
    schedule_check text not null,
    support        double precision not null,
    oppose         double precision not null,
    confirm_burst  boolean not null,
    deny_burst     boolean not null,
    created_at     timestamptz not null,
    expires_at     timestamptz not null,
    settled_at     timestamptz
);
create index report_live on report (line_id, expires_at);
create index report_by_claim on report (claim_key, expires_at);

-- One row per user per report. Exact coordinates are never stored, only the distance.
create table evidence (
    id             uuid primary key,
    report_id      uuid not null references report,
    user_id        uuid not null references app_user,
    stance         text not null check (stance in ('CONFIRM', 'DENY')),
    weight         double precision not null,
    established    boolean not null,
    moderator      boolean not null,
    location_check text not null,
    distance_m     int,
    after_settled  boolean not null,
    created_at     timestamptz not null,
    unique (report_id, user_id)
);
create index evidence_by_user on evidence (user_id, created_at desc);

create table crowd_reading (
    id           uuid primary key,
    user_id      uuid not null references app_user,
    service_id   text not null references service,
    service_date date not null,
    station_id   text not null references station,
    coach        int  not null,
    level        int  not null check (level between 1 and 4),
    weight       double precision not null,
    established  boolean not null,
    created_at   timestamptz not null
);
create index crowd_by_service on crowd_reading (service_id, service_date, created_at);
