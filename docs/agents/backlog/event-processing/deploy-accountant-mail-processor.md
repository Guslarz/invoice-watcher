---
title: Deploy the accountant-mail processor to Kubernetes
kind: ops
area: deployment
added: 2026-12-01
status: later
size: M
blocked-by: []
---

Package the application as a container image and wire it into a Kustomize workload managed by
ArgoCD. Configure liveness and readiness probes on the management port and a startup probe if
the deployment's startup budget needs one.

Provision topics with explicit retention and capacity, protect broker and persistence access,
and verify durable processing through restarts. Include the authenticated operator recovery
interface and document how to investigate a stopped listener or replay a quarantined record.
