---
title: Move backend selector configuration binding out of capability APIs
kind: tech-debt
area: build
added: 2026-11-29
status: later
size: M
blocked-by: []
---

Replace the API binding declarations `EventProducerProperties`, `ProcessingDaoProperties` and
`UserConfigurationDaoProperties` under
[ADR-0027](../adr/0027-keep-spring-configuration-binding-in-implementations.md). Their annotated
records contribute selector metadata. Backend guards and child prefixes consume their constants,
and the records have no runtime binding registration. Keep the shared keys and prefixes
framework-independent and decide where to declare the selector metadata across implementations.

Schedule this after the mail-attachment work has settled and recheck module overlap. Preserve
guarded activation, required backend wiring, external keys, selector descriptions and generated
implementation hints in compiled and packaged metadata.
