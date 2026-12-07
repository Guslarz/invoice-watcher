---
id: SPEC-PAYMENT-RECOGNITION
title: Payment evidence from Alert24
status: implemented
audience: [operator, developer]
modules:
  - apps/payment-recognition-app
  - libs/payment-recognition/api
  - libs/payment-recognition/impl
---

# Payment evidence from Alert24

## Purpose

Recognize the transfer reported in the supported Erste Bank Polska Alert24 e-mail and
publish traceable evidence for an operator or a downstream matching stage.

## Behavior

- **PAYMENT-RECOGNITION-001** The payment-recognition stage consumes `mail.ingested` version 1
  under its own consumer group. It recognizes the Polish Alert24 outgoing account-debit HTML
  template using the Erste Bank Polska markers, debit heading and operation details. Unrelated
  mail completes without a recognition result. Recognizable alerts in an unsupported layout
  produce review-required evidence with an allowlisted reason. The extractor reads the supplied
  body without rendering it or retrieving linked resources and attachments.
- **PAYMENT-RECOGNITION-002** The stage emits `payment.evidence.recognized` version 1 under the
  processor result envelope and original tenant key. Evidence includes the reported state, exact
  positive decimal amount and currency, operation and booking dates as calendar dates, source
  and destination account identifiers when present, recipient name and payment title when
  present, and the optional Alert24 message identifier. The supported booked-debit variant
  reports `BOOKED` when the debit and valid booking date are explicit. The amount comes from
  the transaction details. If the heading supplies an amount, it agrees with the transaction
  details for a completed extraction. The result excludes balance, full HTML and links.
- **PAYMENT-RECOGNITION-003** Every evidence item carries separate extraction confidence
  (`HIGH` or `PARTIAL`) and source trust (`UNVERIFIED`). A missing, invalid or ambiguous
  required field, conflicting amounts or unsupported layout yields `PARTIAL` evidence and
  review-required outcome with allowlisted reasons. Unambiguous fields remain available and
  unknown fields are absent. Amount, currency, operation date, booking date and debit direction
  are required for `HIGH`. The stage uses neither the e-mail timestamp as a transfer date nor
  the balance as a transaction amount. No evidence emitted by this stage is eligible on its
  own to support automatic paid status.
- **PAYMENT-RECOGNITION-004** Each mail occurrence at a given processing version has one
  effective recognition outcome across delivery, restart and replay. The evidence identity
  is tenant- and source-scoped and is stable across processing versions. The processor result
  identity distinguishes processing versions. The Alert24 message identifier identifies the
  reported notification. Transfer identity remains absent for this template and transfer
  association requires review. Distinct occurrences retain their own evidence and are never
  merged by amount, date, recipient, title or notification identifier.
- **PAYMENT-RECOGNITION-005** The application exposes status-only HTTP liveness and readiness
  probes on its management listener. Liveness is independent of Kafka and persistence.
  Readiness requires application startup and a running stage listener. A running listener may
  pause during dependency recovery. Kafka consumption is controlled by the processor runtime.

## Acceptance

- **PAYMENT-RECOGNITION-001** Given a synthetic copy of the supplied Polish template with
  changed styling and unrelated e-mails including incoming and balance-only alerts, when
  ingested, then only the supported outgoing transfer produces a completed result. Given
  recognizable template markers with an incompatible layout, then a review result is emitted.
  HTML with external URLs and attachment references triggers no network or object-store reads.
- **PAYMENT-RECOGNITION-002** Given a booked alert with grouped PLN decimals, different
  operation and booking dates, leading-zero account numbers, recipient, title, notification
  identifier and balance, when processed, then the expected typed evidence is published under
  the original tenant key with PROCESSOR-004 provenance. The two dates remain distinct and
  the result excludes balance, HTML and links.
- **PAYMENT-RECOGNITION-003** Given incomplete or conflicting fields, when processed, then
  available values survive in a review result, uncertain values remain absent, and the stage
  does not infer a booking from the message date. Given matching or forged From, brand or
  authentication-looking text, emitted source trust remains unverified even at high extraction
  confidence. Diagnostic outputs exclude financial values and free text.
- **PAYMENT-RECOGNITION-004** Given duplicate Kafka delivery, replay and a restart with durable
  state, when processing the same mail occurrence at the same version, then there is one
  effective result. Given separate occurrences with identical fields, or with the same
  Alert24 message identifier, then evidence identities differ and transfer association is
  flagged for review. A new processing version changes the result identity and preserves the
  evidence identity. Different tenants never share either identity.
- **PAYMENT-RECOGNITION-005** Given a ready application in an automated test, when the listener
  stops, then readiness drops, liveness stays up, and readiness returns when listener execution
  resumes.

## Configuration

- [Payment recognition topics](../../reference/configuration.md#invoice-watcher-payment-recognition).
- [Shared processor configuration](event-processing.md#configuration).

## Out of scope

Sender authentication, transfer-level correlation, additional alert variants, attachment
recognition, invoice matching and payment-status projection.
