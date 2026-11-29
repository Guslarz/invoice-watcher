---
title: Move event processor configuration binding into its implementation
kind: tech-debt
area: events
added: 2026-11-29
status: later
size: M
blocked-by: []
---

Move `ProcessorProperties` and `ReplayProperties` from the event processor API to the core
implementation under [ADR-0027](../adr/0027-keep-spring-configuration-binding-in-implementations.md).
The Kafka lifecycle consumes processor runtime settings and derives its binding prefix from the
core prefix. Determine which runtime values and naming constants Kafka needs and expose only
those through a Spring-independent contract. The core implementation is the sole consumer of
`ReplayProperties`.

Schedule this after the mail-attachment work has settled. Recheck its module changes and verify
startup, validation, external keys and defaults, generated reference, and packaged metadata.
