-- Who filed a report, so they can edit or delete it. Empty for older reports, and once the author took theirs back
-- while others still stand behind it.
alter table report add column author_id uuid references app_user;
