---
id: SPEC-USER
title: User configuration
status: implemented
audience: [user, operator, developer]
modules:
  - libs/dao/user-configuration/api
  - libs/dao/user-configuration/firestore-impl
  - libs/dao/user-configuration/jpa-impl
  - libs/mail-producer/mock/user
---

# User configuration

## Purpose

InvoiceWatcher needs to know whose mailboxes to watch and how to reach them. This configuration
is stored in a database and read at the start of every scan, so changes take effect without a
restart.

## Behavior

### Model

- **USER-001** A **user** has a unique name — their e-mail address — and zero or more **mailbox
  configurations**. Initial registration requires a mailbox; disconnecting it can leave none.
- **USER-002** A mailbox configuration has an IMAP server, credentials (either a username
  and encrypted password or a Google mailbox identity and encrypted OAuth refresh grant), and one
  or more folders. Credential types are explicitly distinguished in storage; legacy credentials
  without a type remain basic authentication.

- **USER-003** A folder has a name as seen by the mail server (e.g. `INBOX`, `Invoices`,
  `INBOX/Bills`), an optional start date (see MAIL-023) and a scan position (see MAIL-020).
- **USER-004** Configuration is read anew at the beginning of every scan. During normal
  operation the mail producer writes folder scan positions and OAuth grant refresh/status
  metadata; the registration backend writes user-owned configuration through the registration
  capability.

- **USER-005** A user can have one optional accountant e-mail address in shared user configuration.
  The accountant-mail processor looks up that address by the exact mail event key in the
  environment's user-configuration database. Both supported storage modes expose it. Existing
  users without the field have no accountant configured. Mailbox and folder updates preserve
  the address. A committed address change applies to subsequent processing of new mail
  occurrences.

### Storage

- **USER-010** User configuration storage is selected for both registration and the
  mail producer with invoice-watcher.user-configuration.dao.mode: firestore or jpa. Both
  applications in an environment use the same database. A missing or unknown value fails startup
  identifying the required storage interface. Ambiguous required storage implementations also fail
  startup. Registration changes are visible to scans begun after the commit without
  copying or synchronizing user records between databases. API metadata alone creates no selector
  or backend bean; the active registration/scanning capability requires the selected implementation.

- **USER-011** In `firestore` mode, users are stored in Firestore in Datastore mode, kind
  `mail-producer-users` (one entity per user, keyed by name, with the mailbox configurations
  embedded), and folders in kind `mail-producer-folders` (one entity per folder, referenced from
  the mailbox configuration by id). The folder entity holds the start date (ISO-8601 text), the
  UIDVALIDITY and the last UID.
- **USER-012** In `firestore` mode, setting `...dao.firestore.host` connects to a Datastore
  emulator without credentials; otherwise the application uses Google default credentials and the
  database `...dao.firestore.database-id`.
- **USER-013** In `jpa` mode the database is either a JDBC data source configured with
  `...dao.jpa.data-source.basic.*` (URL, username, password, driver), or, when
  `...dao.jpa.data-source.gcp.*` (instance connection name, database name) is set, a Cloud SQL for
  PostgreSQL instance reached through the Cloud SQL socket factory with IAM database
  authentication: the database user is the service account of the Google default credentials
  (its email without `.gserviceaccount.com`), with no password. Exactly one of them must be set;
  otherwise the application fails to start and names both properties. With `gcp.*` and default
  credentials that are not a service account, the application fails to start. Schema handling and dialect
  are set with `...dao.jpa.ddl-auto` and `...dao.jpa.dialect`. `...dao.jpa.ddl-auto` and
  `...dao.jpa.dialect` are required in `jpa` mode; the properties of the chosen data source
  (`basic.url`, `gcp.instance-connection-name`, `gcp.database-name`) are required once that data
  source is set. A violation fails the startup and names the property. No environment provisions
  Cloud SQL today; dev uses Firestore.

### Mock user

- **USER-030** When `invoice-watcher.mail-producer.mock.user.enabled=true`, the application
  creates or replaces, at startup, one user from properties: name and username `...email`,
  server `...host` and `...port` (default 993), password `...password` (encrypted value) and the
  folders listed in `...folders`. With the mock user enabled, `...host`, `...email`, `...password`
  and at least one folder are required, and `...port` is between 1 and 65535. A violation fails
  the startup and names the property.
- **USER-031** Every replace resets the mock user's folders: their start date is set to ten days
  before the start and their scan position is cleared. Each restart therefore picks up the last
  ten days of mail again.

- **USER-014** Existing manually provisioned users are not automatically claimed by matching
  email address. A registration collision leaves their configuration unchanged; an operator must
  explicitly resolve it before that email address can register.

## Acceptance

- **USER-004** Given a running application, when a folder is added to a user in the database,
  then the next scan scans that folder without a restart.
- **USER-010** Given `invoice-watcher.user-configuration.dao.mode=jdbc`, when the application starts,
  then it fails with an error naming `invoice-watcher.user-configuration.dao.mode`. Given no `dao.mode`,
  the same.
- **USER-013** Given `invoice-watcher.user-configuration.dao.mode=jpa` and no `ddl-auto`, when the
  application starts, then it fails with an error naming
  `invoice-watcher.user-configuration.dao.jpa.ddl-auto`. Given `basic.*` set without `url`, the same for
  `invoice-watcher.user-configuration.dao.jpa.data-source.basic.url`.
- **USER-030** Given the mock user properties for `jan@example.com` with folders `INBOX` and
  `Invoices`, when the application starts, then the database contains exactly one user
  `jan@example.com` with these two folders.
- **USER-030** Given the mock user enabled without `host`, when the application starts, then it
  fails with an error naming `invoice-watcher.mail-producer.mock.user.host`. Given the mock user
  disabled and no other mock user properties, the application starts.
- **USER-031** Given the mock user exists with a scan position, when the application restarts,
  then its folders have no position and a start date ten days before the restart.

- **USER-004** Given a saved mailbox change, when the next scan starts, then it uses the new
  configuration without restarting the producer.
- **USER-014** Given a manually provisioned email, when a new identity registers that email, then
  registration conflicts and the existing data remains unchanged.
- **USER-002** Given old basic-auth entities and new OAuth entities, when read, then the credential
  types round-trip without exposing secrets or changing existing mailbox behavior.
- **USER-010** Given either shared persistence implementation and both applications configured
  for one database, when registration commits a change, then the producer's next query sees it
  without an event consumer or sync job; both applications reject missing/invalid storage mode.

- **USER-005** Given a configured user and a legacy user without the field in each storage mode,
  when the processor looks up each user by exact key, then it receives only the configured
  user's accountant address, without mailbox credentials or folder data. Given a mailbox or
  folder update, then the address survives. Given an address change, then the next new mail
  occurrence uses the changed address without a restart.

## Configuration

Properties, their types, defaults and meaning are listed in the generated reference:

- [`invoice-watcher.user-configuration.dao`](../../reference/configuration.md#invoice-watcher-user-configuration-dao)
- [`invoice-watcher.user-configuration.dao.firestore`](../../reference/configuration.md#invoice-watcher-user-configuration-dao-firestore)
- [`invoice-watcher.user-configuration.dao.jpa`](../../reference/configuration.md#invoice-watcher-user-configuration-dao-jpa)
- [`invoice-watcher.mail-producer.mock.user`](../../reference/configuration.md#invoice-watcher-mail-producer-mock-user)

## Out of scope

- Self-service management is specified by [user registration](user-registration.md).
- Several users sharing a mailbox.
