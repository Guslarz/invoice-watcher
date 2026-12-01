---
title: Review mail-producer-docker with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`images/mail-producer-docker`](../../../../images/mail-producer-docker/build.gradle.kts).
Review Dockerfile and image configuration for redundant steps. Preserve the Java runtime, packaged
application, entrypoint and image labels.

Check the [applicable spec](../../specs/build-and-release.md) and run `./gradlew :images:mail-producer-docker:assemble`.
