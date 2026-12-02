---
title: Build invoice recognition from mail evidence
kind: idea
area: events
added: 2026-11-11
status: later
size: L
blocked-by: []
---

Stage 1 in the [initiative roadmap](README.md) (ADR-0010, ADR-0011). Implement a separate
invoice-recognition consumer/service that reads mail-derived input and emits versioned invoice facts
with source evidence refs, extraction method/version and confidence. Use idempotent keyed upserts,
handle ambiguous/low-confidence results as review states, and fail safely for unsupported content.
Evaluate rules-based extraction first; treat AI-assisted extraction as an explicit, approved
data-handling and quality/cost choice in the implementing plan/spec. Depends on available message
content, stable source identity and attachment strategy.

Private untrusted PDF evidence access is implemented in the attachment capability. This note
remains later: its recognition contract, document parsing/safety boundary and complete recovery
window still need their own plan; malware scanning is a separate much later consideration.

Cover two mail sources in the recognition plan:

- **Invoices attached as PDFs.** Start with PDFs that have a text layer. Extract the seller's tax
  ID, invoice number, issue date, gross amount, currency and payment due date when present. Define
  a review outcome for scanned or unreadable documents and consider OCR separately.
- **Invoice issuance notifications in the mail body.** A message can report that an invoice was
  issued and state its amount with no attachment, invoice number or due date. Emit a partial,
  source-linked notification and leave unavailable fields absent. Keep the notification
  reviewable when the customer's invoice cannot yet be identified.

If the same invoice later arrives as a PDF, use reliable identifiers such as the seller's tax ID
and invoice number to link the two sources. Keep them separately traceable when identity is
ambiguous. An amount shared by two records is insufficient to identify an invoice.
