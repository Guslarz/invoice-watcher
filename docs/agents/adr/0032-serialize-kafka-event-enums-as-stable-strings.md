---
id: ADR-0032
status: accepted
date: 2026-12-01
---

# ADR-0032: Serialize Kafka event enums as stable strings

## Context

Kafka consumers read versioned JSON contracts independently of the Java types that produce them.
An enum's ordinal can change when constants are reordered or inserted before it. That can change
the meaning of records already retained in Kafka.

## Decision

Use documented JSON string values for categorical enum fields in new Kafka event contracts.
Preserve each published value and its meaning through Java enum reorderings and internal renames.
If the wire value follows the Java constant name, use an explicit mapping when the constant is
renamed. Apply the event schema evolution rules for changes to published values.

## Consequences

Consumers can read categorical values without the producer's enum definition. Tests can assert the
wire values directly. A change to a published string receives the same compatibility review as
other changes to the event schema.
