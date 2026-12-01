---
title: Review oauth-google-impl with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/oauth/google/impl`](../../../../libs/oauth/google/impl/build.gradle.kts).
Review token refresh and revocation request handling. Preserve timeouts, error classification and
credential redaction.

Check the [applicable spec](../../specs/mail-scanning.md) and run `./gradlew :libs:oauth-google-impl:check`.
