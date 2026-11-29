---
title: Review user-registration-backend-docker with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`images/user-registration-backend-docker`](../../../../images/user-registration-backend-docker/build.gradle.kts).
Review Dockerfile and image configuration. Preserve the registration backend runtime, packaged
application and image contract.

Check the [applicable spec](../../specs/build-and-release.md) and run `./gradlew :images:user-registration-backend-docker:assemble`.
