-- SAMPLE DATA. Every fifth generated train is marked as air-conditioned. No complete public list of AC trains was found.
alter table service add column ac boolean not null default false;

update service set ac = true
where id in (select id from (select id, row_number() over (partition by line_id, direction order by right(id, 4), id) as n
                             from service) numbered
             where n % 5 = 3);
