---
title: Review secret-aes with Ponytail
kind: tech-debt
area: secrets
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/secret/aes`](../../../../libs/secret/aes/build.gradle.kts).
Review the AES implementation and converters for local duplication. Preserve encrypted data
compatibility, validation and decryption boundaries.

Check the [applicable spec](../../specs/secret-encryption.md) and run `./gradlew :libs:secret-aes:check`.
