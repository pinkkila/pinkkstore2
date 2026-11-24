-- Spring Modulith's event publication registry, the transactional outbox for events between modules (ADR 0006).
-- Copied from the current (v2) schema in spring-modulith-events-jdbc 2.1.1,
-- org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql, without IF NOT EXISTS: Flyway creates
-- it exactly once. Modulith's own schema initialization is turned off in application.yaml, and
-- EventPublicationRegistryTests checks that Modulith works with this table. Compare it with the jar's file when
-- upgrading Spring Modulith.
CREATE TABLE event_publication
(
    id                     uuid        NOT NULL,
    listener_id            text        NOT NULL,
    event_type             text        NOT NULL,
    serialized_event       text        NOT NULL,
    publication_date       timestamptz NOT NULL,
    completion_date        timestamptz,
    status                 text,
    completion_attempts    int,
    last_resubmission_date timestamptz,
    PRIMARY KEY (id)
);

CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);
