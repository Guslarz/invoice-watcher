---
title: Review mail-attachment-impl with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-attachment/impl`](../../../../libs/mail-attachment/impl/build.gradle.kts).
Review attachment selection and retention orchestration. Preserve read limits, deduplication and
replay semantics.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:mail-attachment-impl:check`.
