package com.guslarz.invoicewatcher.accountantmailprocessor.api.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.Builder;

/** Evidence for accountant.obligation.recognized v1. Review results may omit uncertain fields. */
@Builder
public record AccountantObligationEvidence(
    AccountantObligationKind kind,
    YearMonth period,
    BigDecimal amount,
    String currency,
    LocalDate dueDate,
    String recipientAccount,
    String sourceLocation) {

  @Override
  public String toString() {
    return "AccountantObligationEvidence[redacted]";
  }
}
