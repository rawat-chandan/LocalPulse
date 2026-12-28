-- The coach the person sat in when they said how full a coach is. Empty for older readings.
alter table crowd_reading add column in_coach int;
create index crowd_by_user on crowd_reading (user_id, service_id, created_at desc);
