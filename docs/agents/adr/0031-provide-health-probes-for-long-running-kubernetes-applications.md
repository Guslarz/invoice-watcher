---
id: ADR-0031
status: accepted
date: 2026-12-01
---

# ADR-0031: Provide health probes for long-running Kubernetes applications

## Context

Kubernetes uses probes to decide when a container has started, whether it should receive traffic
and whether restarting it may recover from a local failure. InvoiceWatcher has HTTP services,
a Kafka broker and applications that consume work in the background.

## Decision

- Give each long-running application deployed to Kubernetes a liveness and readiness probe.
  Add a startup probe when initialization can take longer than the liveness budget.
- Choose HTTP, exec, TCP or gRPC according to the health signal exposed by the application.
  For one-shot commands, use their process exit status to report completion or failure.
- Keep shared dependencies such as Kafka and the database outside liveness. A liveness failure
  should identify an application condition that a restart can recover.
- Define readiness in terms of the work the application can accept. For a background consumer,
  document what the signal checks and how the application pauses or resumes consumption.
  Kubernetes readiness changes Pod readiness and Service routing. Kafka flow control belongs
  to the consumer.
- Expose minimal status from probes. Keep diagnostic details in operator tooling.

## Consequences

The application and its workload configuration define a matching health contract. An external
outage can make work temporarily unavailable while the application remains live. Readiness
checks for consumers are observable even when there is no Service routing traffic to the Pod.
