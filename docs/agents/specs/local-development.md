---
id: SPEC-LOCAL-DEV
title: Local development stack
status: implemented
audience: [developer]
modules: [scripts, apps/user-registration-backend-app, apps/user-registration-frontend-app, apps/mail-producer-app, libs/dao/user-configuration/jpa-impl]
---

# Local development stack

## Purpose

Developers run and inspect independent InvoiceWatcher stacks from linked worktrees using
one local command and predictable service addresses.

## Behavior

- **LOCAL-DEV-001** The local stack command starts the registration frontend, registration
  backend, mail producer, Kafka and H2 for the invoking checkout. Startup succeeds after those
  services pass their readiness checks and the required Kafka topic and H2 schema are available.
- **LOCAL-DEV-002** Startup identifies each of the six available slots by its starting port.
  The starting ports are 9000, 9100, 9200, 9300, 9400 and 9500. Each slot is a block of six
  consecutive TCP ports. Each service port is the slot's starting port plus its fixed offset.
  With no explicit slot, startup uses the invoking checkout's active slot, if any, or allocates
  the available slot with the lowest starting port. Startup reports an error if no slot is available.
- **LOCAL-DEV-003** Concurrent startups in linked worktrees reserve different slots. An explicit
  slot claimed by another checkout or blocked by an occupied port fails with a diagnostic.
  Repeating startup for a ready stack in the invoking checkout reports that stack's existing
  endpoints.
- **LOCAL-DEV-004** Each checkout's stack owns its own Docker Compose project, Kafka data,
  registration database, mail attachment data and logs. Startup applies slot-derived settings
  over shared local configuration without writing to the shared source files.
- **LOCAL-DEV-005** The status command reports the invoking checkout's slot, endpoints and
  service states. The logs command reads that checkout's stack output and can select a service.
- **LOCAL-DEV-006** The stop command stops only the invoking checkout's services, retains its
  persistent local data and releases its slot once the services have stopped. Failed startup
  rolls back services started for that attempt. If cleanup cannot be confirmed, the CLI retains
  ownership information and reports which resources still need attention.
- **LOCAL-DEV-007** A ready stack listens on the host only through the ports assigned to its
  enabled services. Spring Boot Actuator shares each application's HTTP port. Kafka publishes
  only its assigned host port. The backend JDWP port listens only when enabled.
- **LOCAL-DEV-008** The repository's shared entry points for local stack startup, standalone
  Kafka, secret-helper operations and documentation preview are command-line commands.
  The IDE debugger attaches to the backend's optional JDWP listener.

## Acceptance

- **LOCAL-DEV-001** Given a checkout with the documented local prerequisites and disposable data,
  when the developer runs `up`, then both app readiness endpoints, the frontend, Kafka and H2
  respond, and the topic and schema exist before dependent applications are reported ready.
- **LOCAL-DEV-002** Given `up --slot 9000` and `up --slot 9100`, when the stacks start, then the service
  addresses, Angular proxy, OAuth public origin, Kafka host address, H2 JDBC URL and JDWP port
  agree with the documented mapping. Given a ready stack, when `up` is repeated without a
  slot, then the output reports its current slot. Given the six slot allocations, when a seventh
  checkout requests an automatic slot, then startup reports that the pool is exhausted. An
  explicit value outside the configured starting ports, including a port inside a slot such
  as 9103, is rejected.
- **LOCAL-DEV-003** Given two linked worktrees starting without a slot concurrently, when the
  allocation completes, then they have different slots. Given a claimed or occupied explicit
  slot, when another checkout requests it, then startup reports the collision before replacing
  or starting resources in that slot.
- **LOCAL-DEV-004** Given linked local configuration sources, when both worktrees start, then
  the sources stay byte-for-byte unchanged and each instance uses its own Compose project and
  persistent data paths.
- **LOCAL-DEV-005** Given a running stack and recorded output from multiple services, when
  `status` and `logs <service>` run in its checkout, then they show that instance's endpoints,
  current service states and only the requested service's output as applicable.
- **LOCAL-DEV-006** Given two running stacks, when one stops, then its listeners are gone and
  the other stack stays ready. Restarting uses the existing local data. Given a startup failure
  after resources have been created, when startup exits, then it has stopped its resources or
  reported incomplete cleanup and retained the slot. An unavailable supervisor is never proof
  that its child services have stopped.
- **LOCAL-DEV-007** Given two stacks with different slots and a local configuration fixture that
  requests a separate Actuator port, when both report ready, then the actual host listeners
  owned by each stack match its exact enabled port set. Actuator readiness responds on the
  assigned backend and producer HTTP ports. The check covers IPv4 and IPv6, the app and launcher
  process trees, and Docker-published ports. One stack runs with JDWP enabled and one without it.
  An unexpected listener owned by the stack fails the check.
- **LOCAL-DEV-008** Given a checkout with the documented prerequisites, when a developer
  follows the command-line setup, then `up` starts the stack using the relocated configuration,
  standalone Kafka commands and topic initialization resolve the same files, and the secret
  helper, documentation preview and debugger instructions refer to available entry points. The
  repository contains no `.run/` directory and the current documentation contains no live
  references to it.

## Configuration

The CLI uses the checkout's existing ignored Spring local-profile configuration. It supplies
the runtime addresses and local data paths for the selected slot.

## Out of scope

- Cloud deployments, hosted mail delivery and live OAuth verification.
