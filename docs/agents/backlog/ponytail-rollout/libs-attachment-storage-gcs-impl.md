---
title: Review attachment-storage-gcs-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/attachment-storage/gcs-impl`](../../../../libs/attachment-storage/gcs-impl/build.gradle.kts).
Review cloud storage request handling. Preserve private access, immutable writes, object keys and
expiry behavior.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:attachment-storage-gcs-impl:check`.
