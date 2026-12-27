create table lost_item (
    id          uuid primary key,
    user_id     uuid not null references app_user,
    kind        text not null check (kind in ('LOST', 'FOUND')),
    category    text not null,
    line_id     text not null references line,
    station_id  text not null references station,
    coach       int check (coach between 1 and 15),
    happened_on date not null,
    description text not null check (length(description) <= 200),
    created_at  timestamptz not null,
    returned_at timestamptz
);
create index lost_item_open on lost_item (line_id, created_at desc) where returned_at is null;

-- One private conversation per item and person who answers it.
create table lost_chat (
    id        uuid primary key,
    item_id   uuid not null references lost_item,
    user_id   uuid not null references app_user,
    unique (item_id, user_id)
);

create table lost_message (
    id         uuid primary key,
    chat_id    uuid not null references lost_chat,
    from_owner boolean not null,
    body       text not null check (length(body) <= 300),
    created_at timestamptz not null
);
create index lost_message_by_chat on lost_message (chat_id, created_at);
