-- Partitioned variant of postgresql_tables.sql using pg_partman.
--
-- Use this instead of postgresql_tables.sql when the log table needs
-- time-range partitioning + automatic retention. Recommended for any
-- production consumer expecting more than a few million rows over the
-- table's lifetime, since scans/queries stay bounded to the relevant
-- partitions and old data is dropped by DROP PARTITION rather than DELETE.
--
-- Prerequisites: the `partman` extension must be installed and available
-- in the connecting role's search_path:
--   CREATE EXTENSION IF NOT EXISTS pg_partman SCHEMA partman;
--
-- Note: partitioned tables in PostgreSQL cannot have a global PRIMARY KEY
-- on the id column alone — a PK must include the partition key
-- (time_started). We omit the PK entirely because the library's INSERT
-- does not use ON CONFLICT and the sequence guarantees uniqueness. If you
-- need row-level uniqueness enforced across all partitions for other
-- reasons, add `PRIMARY KEY (id, time_started)` on the template.

create sequence scheduled_execution_log_id_seq
    cache 100
    start with 1;

-- Template table — pg_partman clones this for every new partition. Column
-- defaults declared here (via LIKE INCLUDING DEFAULTS below) propagate to
-- partitions, so the sequence-backed DEFAULT on id is inherited.
create table public.scheduled_execution_logs_template
(
    id                   bigint                   not null default nextval('scheduled_execution_log_id_seq'),
    task_name            text                     not null,
    task_instance        text                     not null,
    task_data            bytea,
    picked_by            text,
    time_started         timestamp with time zone not null,
    time_finished        timestamp with time zone not null,
    succeeded            boolean                  not null,
    duration_ms          bigint                   not null,
    exception_class      text,
    exception_message    text,
    exception_stacktrace text
);

create index idx_stl_template_started on public.scheduled_execution_logs_template (time_started);
create index idx_stl_template_task_name on public.scheduled_execution_logs_template (task_name);
create index idx_stl_template_exception_class on public.scheduled_execution_logs_template (exception_class);

-- Partitioned parent — inserts route to the correct child partition
-- based on time_started. INCLUDING DEFAULTS makes the id column inherit
-- the sequence-backed default so the library's column-less INSERT works.
create table public.scheduled_execution_logs
(
    like public.scheduled_execution_logs_template including defaults including indexes excluding constraints
)
    partition by range (time_started);

-- Hand pg_partman the parent + template. Adjust p_interval and p_premake
-- to match your write volume and query patterns. Daily partitions with 7
-- days of look-ahead is a reasonable starting point.
select partman.create_parent(
               p_parent_table := 'public.scheduled_execution_logs',
               p_control := 'time_started',
               p_interval := '1 day',
               p_type := 'range',
               p_premake := 7,
               p_start_partition := CURRENT_TIMESTAMP::text,
               p_default_table := true,
               p_template_table := 'public.scheduled_execution_logs_template'
       );

-- Retention. 30 days is a common default; adjust to your compliance and
-- debugging needs. retention_keep_table = false makes pg_partman DROP the
-- partition instead of detaching it — no reclaim step needed.
update partman.part_config
set retention            = '30 days',
    retention_keep_table = false
where parent_table = 'public.scheduled_execution_logs';

-- Kick off initial partition creation. In production, schedule
-- partman.run_maintenance() to run periodically (once/day is typical)
-- via a cron job or pg_cron so new partitions are pre-created and old
-- ones are dropped on schedule.
select partman.run_maintenance();
