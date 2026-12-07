package com.guslarz.invoicewatcher.paymentrecognition.api.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;

/** Reported payment facts for payment.evidence.recognized v1. Uncertain fields are absent. */
@Builder
public record PaymentEvidence(
    String evidenceId,
    PaymentReportedState reportedState,
    BigDecimal amount,
    String currency,
    LocalDate operationDate,
    LocalDate bookingDate,
    String sourceAccount,
    String recipientAccount,
    String recipientName,
    String paymentTitle,
    String notificationId,
    PaymentExtractionConfidence extractionConfidence) {

  public static final String SOURCE_TRUST = "UNVERIFIED";
  public static final String TRANSFER_IDENTITY_STATUS = "REVIEW_REQUIRED";

  @Override
  public String toString() {
    return "PaymentEvidence[redacted]";
  }
}
