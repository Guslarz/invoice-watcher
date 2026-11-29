---
title: Review secret-api with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/secret/api`](../../../../libs/secret/api/build.gradle.kts).
Review the secret value and factory interfaces. Preserve redaction and the boundary for accessing
plaintext.

Check the [applicable spec](../../specs/secret-encryption.md) and run `./gradlew :libs:secret-api:check`.
