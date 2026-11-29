---
title: Review testing-testcontainers with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`libs/testing/testcontainers`](../../../../libs/testing/testcontainers/build.gradle.kts).
Review shared container setup and fixture lifecycle. Preserve image pins and test isolation.

Check the [applicable spec](../../specs/build-and-release.md) and run `./gradlew :libs:testing-testcontainers:check`.
