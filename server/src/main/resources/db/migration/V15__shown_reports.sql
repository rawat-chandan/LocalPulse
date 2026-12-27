-- Reports that may warn people outside the feed: confirmed, or backed by a trusted person near the station and not part
-- of a burst. New accounts alone can never raise a warning. The reader still checks expires_at.
create view warning_report as
select r.id, r.type, r.line_id, r.station_id, r.service_id, r.platform, r.water_level, r.created_at, r.expires_at,
       r.status = 'VERIFIED' as confirmed
from report r
where r.status = 'VERIFIED'
   or (r.status = 'UNVERIFIED' and not r.confirm_burst
       and exists (select 1 from evidence e
                   where e.report_id = r.id and e.stance = 'CONFIRM' and e.established and e.location_check = 'NEAR'));
