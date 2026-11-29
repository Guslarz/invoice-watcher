---
title: Review frontend with Ponytail
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: S
blocked-by: []
---

Use [Ponytail](../../guidelines/ponytail.md) to look for simplifications in
[`frontend`](../../../../frontend/build.gradle.kts).
Review shared workspace tasks, UI components and catalogue in `frontend/libs/ui`. Preserve the
frozen toolchain, shared tokens, accessibility and visual baselines. Coordinate application-shell
work with the [registration frontend review](apps-user-registration-frontend-app.md).

Check the [applicable spec](../../specs/build-and-release.md) and run `./gradlew :frontend:check`.
