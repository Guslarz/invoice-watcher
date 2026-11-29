---
title: Review user-registration-frontend-docker with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`images/user-registration-frontend-docker`](../../../../images/user-registration-frontend-docker/build.gradle.kts).
Review frontend image and server configuration. Preserve static asset serving, routing, and
delegation of backend requests.

Check the [applicable spec](../../specs/build-and-release.md) and run `./gradlew :images:user-registration-frontend-docker:assemble`.
