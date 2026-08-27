create sequence scheduled_execution_log_id_seq cache 100;

create table scheduled_execution_logs
(
    id                   BIGINT                   not null default nextval('scheduled_execution_log_id_seq') primary key,
    task_name            text                     not null,
    task_instance        text                     not null,
    task_data            bytea,
    picked_by            text,
    time_started         timestamp with time zone not null,
    time_finished        timestamp with time zone not null,
    succeeded            BOOLEAN                  not null,
    duration_ms          BIGINT                   not null,
    exception_class      text,
    exception_message    text,
    exception_stacktrace text
);

CREATE INDEX stl_started_idx ON scheduled_execution_logs (time_started);
CREATE INDEX stl_task_name_idx ON scheduled_execution_logs (task_name);
CREATE INDEX stl_exception_class_idx ON scheduled_execution_logs (exception_class);
