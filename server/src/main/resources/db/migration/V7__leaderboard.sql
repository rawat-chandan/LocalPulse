-- Set only by people who choose to be on the leaderboard. Everyone else stays unnamed.
alter table app_user add column nickname text;
create unique index app_user_nickname on app_user (lower(nickname));
create index trust_event_recent on trust_event (created_at);
