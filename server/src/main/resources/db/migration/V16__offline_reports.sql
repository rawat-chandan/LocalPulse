-- When the person was at the station, for answers sent later because the phone had no network. created_at stays the
-- moment the server got it, so a pile of late answers still looks like the burst it is.
alter table evidence add column seen_at timestamptz;
