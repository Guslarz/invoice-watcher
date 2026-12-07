# Specifications

Each specification describes one capability of InvoiceWatcher: what it does, in numbered
clauses, with acceptance criteria. Specifications are the source of truth — code and tests are
checked against them, and user pages explain the same behavior in their own words.

| Spec | Capability | Status |
|------|------------|--------|
| [SPEC-MAIL](mail-scanning.md) | Mail scanning — which mailboxes and messages are read, and when | implemented, with gaps |
| [SPEC-ACCOUNTANT-MAIL](accountant-mail.md) | Monthly obligations from accountant mail | implemented |
| [SPEC-PAYMENT-RECOGNITION](payment-recognition.md) | Payment evidence from Alert24 | implemented |
| [SPEC-PROCESSOR](event-processing.md) | Shared processor operations and recovery | implemented |
| [SPEC-ATTACHMENT](mail-attachments.md) | Private PDF evidence, duplicate reuse and expiry | implemented |
| [SPEC-EVENT](event-publishing.md) | Event publishing — what is sent to Kafka for each message | implemented |
| [SPEC-REG](user-registration.md) | Google sign-in and Gmail self-service registration | implemented |
| [SPEC-USER](user-configuration.md) | User configuration — users, mailboxes, folders and where they are stored | implemented |
| [SPEC-SECRET](secret-encryption.md) | Secret encryption — mailbox passwords and the `secret-helper` tool | implemented |
| [SPEC-DEPLOY](deployment.md) | Deployment — creating an environment and running the application on GKE | implemented |
| [SPEC-RELEASE](build-and-release.md) | Build and release — checks, snapshot images and releases | implemented |
| [SPEC-LOCAL-DEV](local-development.md) | Local development stack and port slots | implemented |
| [SPEC-WORKTREE](worktrees.md) | Developer worktrees — shared local backend configuration | implemented |

| [SPEC-ORCA-WORKER](orca-workers.md) | Orca-hosted repository workers | implemented |

A clause marked *(gap: …)* describes intended behavior that the code does not meet yet; the
referenced note tracks the fix.

| [SPEC-HANDOFF](planning-handoffs.md) | Planning and implementation handoffs | implemented |
