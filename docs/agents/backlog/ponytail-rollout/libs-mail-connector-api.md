---
title: Review mail-connector-api with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-connector/api`](../../../../libs/mail-connector/api/build.gradle.kts).
Review the connection, query and message contracts for duplicate representation. Preserve scan
positions, credentials and message metadata for existing callers.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :libs:mail-connector-api:check`.
