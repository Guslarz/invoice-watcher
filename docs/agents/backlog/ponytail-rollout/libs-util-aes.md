---
title: Review util-aes with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/util/aes`](../../../../libs/util/aes/build.gradle.kts).
Review crypto helper duplication. Preserve AES-GCM format, nonce and tag handling, and errors for
unsupported inputs.

Check the [applicable spec](../../specs/secret-encryption.md) and run `./gradlew :libs:util-aes:check`.
