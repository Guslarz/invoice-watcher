---
title: Verify the integrated mail-to-payment-status workflow
kind: ops
area: events
added: 2026-12-03
status: later
size: M
blocked-by: [event-processing/accountant-mail-format-coverage, event-processing/deploy-accountant-mail-processor, event-processing/invoice-recognition-pipeline, event-processing/invoice-payment-matching-and-status, event-processing/payment-recognition-authenticated-alerts, event-processing/payment-recognition-pdf-evidence]
---

After the remaining event-processing work is complete, choose a verification environment and
exercise mail ingestion, invoice and payment recognition, matching and status together. Include
an Erste Alert24 booked debit, a duplicate delivery, ambiguous transfer evidence and recovery
across a restart. Confirm that unverified evidence alone cannot mark an invoice paid, and that
the status and any review outcome can be traced to their source evidence.
