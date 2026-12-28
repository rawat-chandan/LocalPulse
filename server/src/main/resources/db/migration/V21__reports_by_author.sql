-- A profile lists what its owner reported.
create index report_author on report (author_id, created_at desc);
