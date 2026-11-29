---
title: Review attachment-storage-filesystem-impl with Ponytail
kind: tech-debt
area: persistence
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/attachment-storage/filesystem-impl`](../../../../libs/attachment-storage/filesystem-impl/build.gradle.kts).
Review filesystem adapter operations. Preserve private storage, immutable writes and expiry
behavior.

Check the [applicable spec](../../specs/mail-attachments.md) and run `./gradlew :libs:attachment-storage-filesystem-impl:check`.
