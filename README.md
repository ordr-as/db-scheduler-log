# db-scheduler-log

[![Build](https://github.com/ordr-as/db-scheduler-log/actions/workflows/build.yml/badge.svg)](https://github.com/ordr-as/db-scheduler-log/actions/workflows/build.yml)
[![Maven Central](https://maven-badges.herokuapp.com/maven-central/com.favrit.dbschedulerlog/db-scheduler-log/badge.svg)](https://maven-badges.herokuapp.com/maven-central/com.favrit.dbschedulerlog/db-scheduler-log)
[![License](http://img.shields.io/:license-apache-brightgreen.svg)](http://www.apache.org/licenses/LICENSE-2.0.html)

Forked and adapted for Favrit from [rocketbase-io/db-scheduler-log](https://github.com/rocketbase-io/db-scheduler-log).

## Getting started

1. Add the Maven dependency:

```xml
<dependency>
    <groupId>com.favrit.dbschedulerlog</groupId>
    <artifactId>db-scheduler-log</artifactId>
    <version>${version}</version>
</dependency>
```

2. Create the `scheduled_execution_logs` table using the [PostgreSQL DDL](db-scheduler-log/src/test/resources/postgresql_tables.sql). This fork is Postgres-only.

> :mega: Under heavy task volume, partition the log table by `time_started` (daily is a sensible default) and set a retention policy. Without one the table will grow until it exhausts disk space.

3. Provide an `IdProvider` implementation — there is no bundled default, and any ID scheme that produces cluster-unique `long` values works (a Postgres sequence, TSID, Snowflake, and so on). Then wire the scheduler to the Micrometer-backed `StatsRegistry`:

```java
IdProvider idProvider = new AtomicLong()::incrementAndGet; // example only
final JdbcLogRepository jdbcLogRepository = new JdbcLogRepository(
    dataSource, new JavaSerializer(), JdbcLogRepository.DEFAULT_TABLE_NAME, idProvider);

final Scheduler scheduler = Scheduler
        .create(dataSource)
        .startTasks(hourlyTask)
        .threads(5)
        .statsRegistry(new LogStatsMicrometerRegistry(meterRegistry, List.of(hourlyTask), jdbcLogRepository))
        .build();
```

A Micrometer `MeterRegistry` is required — the library ships only the Micrometer-backed `StatsRegistry`.

## Spring Boot usage

For Spring Boot 4 applications, use `db-scheduler-log-spring-boot-4-starter` — everything wires up via autoconfiguration.

### Prerequisites

- A Spring Boot 4 application.
- A `DataSource` bean whose target schema already contains the `scheduled_execution_logs` table (applied via Flyway, Liquibase, `spring.sql.init`, or manual DDL).
- An `IdProvider` bean — the autoconfig has no default, and startup fails fast if none is present.

### Getting started

1. Add the Maven dependency:
    ```xml
    <dependency>
        <groupId>com.favrit.dbschedulerlog</groupId>
        <artifactId>db-scheduler-log-spring-boot-4-starter</artifactId>
        <version>${version}</version>
    </dependency>
    ```
   `db-scheduler-spring-boot-4-starter` comes in transitively, so you don't need to add it yourself.
2. Configure db-scheduler per its own docs.
3. Run the app.

### Configuration options

Configure via `application.properties` (or `application.yml`):

```
# defaults shown
db-scheduler-log.enabled=true
db-scheduler-log.table-name=scheduled_execution_logs
```
