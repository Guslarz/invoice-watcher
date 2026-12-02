---
id: SPEC-ACCOUNTANT-MAIL
title: Monthly obligations from accountant mail
status: implemented
audience: [user, operator, developer]
modules:
  - apps/accountant-mail-processor-app
  - libs/accountant-mail-processor/api
  - libs/accountant-mail-processor/impl
---

# Monthly obligations from accountant mail

## Purpose

Recognize the obligations reported in a monthly accountant e-mail and publish evidence
for each payment due.

## Behavior

- **ACCOUNTANT-MAIL-001** The accountant-mail stage consumes `mail.ingested` version 1. It selects
  statements using the accountant address from the owning user's shared configuration
  and recognizable monthly statement markers. It parses the mailbox address from the From
  field. The address selects a source for extraction and supplies no independent sender
  authentication. Mail for an unknown user, a user without an accountant address, or a
  nonmatching source emits no result. Configuration storage failures follow PROCESSOR-009.
- **ACCOUNTANT-MAIL-002** From a supported HTML statement the stage recognizes PIT-28 and VAT-7
  in the tax table and one ZUS obligation from the contribution table's “RAZEM do wpłaty” row.
  Contribution breakdown rows do not create obligations. The tax period comes from the closing
  sentence and the contribution period comes from the ZUS section heading. Dates come from the
  corresponding due-date cells. The supported template reports amounts in PLN.
- **ACCOUNTANT-MAIL-003** Each recognized obligation is emitted as
  `accountant.obligation.recognized` version 1, using the processor result envelope and tenant key.
  Its evidence carries the obligation kind (`PIT_28`, `VAT_7` or `ZUS`), reporting period
  (`YYYY-MM`), exact decimal amount, currency, due date (`YYYY-MM-DD`), optional
  `recipientAccount` and a location in the source HTML. The result describes a reported
  obligation. The processor supplies source references, extraction method and version. Full
  source HTML and payment links are excluded from result evidence. Extraction does not follow
  links or initiate payments.
- **ACCOUNTANT-MAIL-004** A recognizable statement with missing, invalid or ambiguous fields
  produces a review-required result for the affected entry or section, retaining unambiguous fields
  and a stable reason. A field without reliable evidence is absent. Other unambiguous entries in
  the statement still produce their own results. An unsupported layout with recognizable statement
  markers produces a statement-level review result.
- **ACCOUNTANT-MAIL-005** Repeated delivery of the same mail occurrence at the same processing
  version has the same effective results. Distinct mail occurrences carry distinct evidence, including
  possible corrections and reminders. Recognition does not treat them as new independent balances
  or automatically supersede an earlier report.
- **ACCOUNTANT-MAIL-006** The stage reads the recipient account from the corresponding obligation
  row, using the ZUS total row for the ZUS account. It emits the value as a string of 26 ASCII
  digits after removing whitespace, preserving leading zeros. Missing, masked and
  format-invalid values leave the optional field absent and do not by themselves require
  review. The field represents the account reported in the mail. Logs, traces, metric labels and
  replay previews exclude the account value.

- **ACCOUNTANT-MAIL-007** The processor exposes Spring Boot Actuator liveness and readiness HTTP
  probes at `/actuator/health/liveness` and `/actuator/health/readiness` on its management HTTP
  listener. The listener uses port 8082 by default and supports overriding it. Probe bodies expose
  status without backend diagnostics or user data.
- **ACCOUNTANT-MAIL-008** Liveness reports the application process's availability without querying
  Kafka or persistence. Readiness is available after application startup and requires the
  configured stage's Kafka listener to be running. Loss of listener execution makes readiness
  unavailable. A live listener may still be idle, awaiting assignment or temporarily paused by
  normal processor retry behavior. Probe state does not control Kafka consumption.

## Acceptance

- **ACCOUNTANT-MAIL-001** Given a configured tenant and accountant, when decoded monthly HTML
  from that address is consumed, then the parser runs. Given another tenant, a different or
  ambiguous From address, or a message without statement markers, then Kafka receives no
  recognition result. Given an unavailable configuration store, then processing defers through
  the runtime's shared-infrastructure handling.
- **ACCOUNTANT-MAIL-002** Given a synthetic quoted-printable e-mail with the example's structure,
  when ingestion decodes it and the stage consumes it, then the period is 2026-10 and the results
  are PIT-28 for 2533.00 due 2026-11-20, VAT-7 for 5265.00 due 2026-11-25 and ZUS for 2618.87
  due 2026-11-20. The ZUS breakdown does not add a fourth item. Given reordered columns and
  styling changes, then header-based extraction returns the same fields.
- **ACCOUNTANT-MAIL-003** Given payment links and other source HTML in the mail, when results
  are emitted, then neither is present in result evidence. Each result identifies its original
  source and version, and parsing performs no network access.
- **ACCOUNTANT-MAIL-004** Given a recognizable statement with a malformed date, duplicate
  candidate, missing ZUS total, or incompatible layout, when consumed, then the relevant result
  is marked for review and any unaffected valid entries remain available.
- **ACCOUNTANT-MAIL-005** Given a duplicate Kafka record and a persistent local processing store,
  when the application restarts and the same source is delivered again, then it emits no additional
  effective items. A different occurrence of a corrected statement retains its own source reference.
- **ACCOUNTANT-MAIL-006** Given a shared synthetic PIT/VAT account with leading zeros and a
  different synthetic ZUS account on the total row, when the statement is processed, then both tax
  results carry the same normalized account and the ZUS result carries its own. Given a blank,
  masked or format-invalid account on an otherwise valid row, then the result has no account and
  remains completed. Emitted diagnostics and replay previews contain no account numbers.

- **ACCOUNTANT-MAIL-007** Given the processor started with valid local dependencies and an
  overridden management port, when both health endpoints are called, then they report their
  status and omit component diagnostics. Verify that only the health Actuator endpoint is exposed.
- **ACCOUNTANT-MAIL-008** Given a healthy processor, when its consumer lifecycle is stopped,
  then readiness returns HTTP 503 and liveness stays HTTP 200. Given the lifecycle restarts with a
  running listener, then readiness returns HTTP 200 again. A listener stopped independently of
  the lifecycle must also make the readiness signal unavailable.

## Configuration

- [Accountant mail processor topics](../../reference/configuration.md#invoice-watcher-accountant-mail-processor).
- [Shared user-configuration storage](user-configuration.md#storage).
