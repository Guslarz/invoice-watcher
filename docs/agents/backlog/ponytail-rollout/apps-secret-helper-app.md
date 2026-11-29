---
title: Review secret-helper-app with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`apps/secret-helper-app`](../../../../apps/secret-helper-app/build.gradle.kts).
Review command dispatch and argument handling. Preserve CLI input and output, error reporting and
secret redaction.

Check the [applicable spec](../../specs/secret-encryption.md) and run `./gradlew :apps:secret-helper-app:check`.
