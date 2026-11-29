---
title: Review mail-producer-mock-user with Ponytail
kind: tech-debt
area: mail-scanning
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/mail-producer/mock/user`](../../../../libs/mail-producer/mock/user/build.gradle.kts).
Review mock user configuration and startup assembly. Preserve profile activation and generated
mailbox and folder data.

Check the [applicable spec](../../specs/user-configuration.md) and run `./gradlew :libs:mail-producer-mock-user:check`.
