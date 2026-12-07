package com.guslarz.invoicewatcher.paymentrecognition.impl.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingInput;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingOutcome;
import com.guslarz.invoicewatcher.eventprocessor.api.model.SourceRecordReference;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.JsonNodeFactory;

class Alert24HandlerTest {

  private static final String TENANT = "tenant@example.test";
  private static final String SOURCE = "imap-v1:" + "a".repeat(64);
  private static final String HTML = """
      <p>Erste Bank Polska S.A.</p>
      <h2>Stan Twojego konta zmniejszył się o <b>1&nbsp;234,56 PLN</b>.</h2>
      Szczegóły:
      <table>
        <tr><th>Do kogo:</th><td></td></tr>
        <tr><th>Ile:</th><td>1&#8239;234,56 PLN</td></tr>
        <tr><th>Kiedy:</th><td>01-11-2026</td></tr>
        <tr><th>Data księgowania:</th><td>02-11-2026</td></tr>
      </table>
      <p>Identyfikator wiadomości: -42</p>
      """;

  private final Alert24Handler uut = new Alert24Handler();

  @Test
  @DisplayName("PAYMENT-RECOGNITION-001: ignores incoming, balance-only and unrelated mail")
  void ignoresUnsupportedMail() {
    // given
    var incoming = HTML.replace("zmniejszył", "zwiększył");
    var balance = HTML.replace("Stan Twojego konta zmniejszył się o", "Saldo konta wynosi");

    // when
    var results = Stream.of(incoming, balance, "<p>Other mail</p>")
        .map(body -> uut.handle(input(body, TENANT, "first"))).toList();

    // then
    assertThat(results).allSatisfy(items -> assertThat(items).isEmpty());
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-001: reviews recognizable mail in an unsupported layout")
  void reviewsRecognizableLayoutWithoutHeading() {
    // given
    var input = input(HTML.replace("h2", "p"), TENANT, "first");

    // when
    var result = uut.handle(input).getFirst();

    // then
    assertThat(result.outcome()).isEqualTo(ProcessingOutcome.REVIEW_REQUIRED);
    assertThat(result.reasonCodes()).containsExactly("unsupported-layout");
    assertThat(result.evidence().has("reportedState")).isFalse();
    assertThat(result.evidence().path("bookingDate").asString()).isEqualTo("2026-11-02");
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-003: preserves partial facts and keeps source trust unverified")
  void reviewsConflictingAndInvalidFields() {
    // given
    var partial = HTML.replace("1&#8239;234,56 PLN", "9,99 PLN")
        .replace("02-11-2026", "31-11-2026");

    // when
    var result = uut.handle(input(partial, TENANT, "first")).getFirst();

    // then
    assertThat(result.outcome()).isEqualTo(ProcessingOutcome.REVIEW_REQUIRED);
    assertThat(result.reasonCodes()).containsExactly("conflicting-amount", "invalid-booking-date");
    var evidence = result.evidence();
    assertThat(evidence.has("amount")).isFalse();
    assertThat(evidence.has("bookingDate")).isFalse();
    assertThat(evidence.has("reportedState")).isFalse();
    assertThat(evidence.path("currency").asString()).isEqualTo("PLN");
    assertThat(evidence.path("operationDate").asString()).isEqualTo("2026-11-01");
    assertThat(evidence.path("extractionConfidence").asString()).isEqualTo("PARTIAL");
    assertThat(evidence.path("sourceTrust").asString()).isEqualTo("UNVERIFIED");
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-002 PAYMENT-RECOGNITION-003: amount and booking are independent")
  void extractsReportedBookingButRejectsAmbiguousRequiredField() {
    // given
    var duplicate = HTML.replace("<tr><th>Kiedy:",
        "<tr><th>Kiedy:</th><td>05-11-2026</td></tr><tr><th>Kiedy:");

    // when
    var result = uut.handle(input(duplicate, TENANT, "first")).getFirst();

    // then
    assertThat(result.outcome()).isEqualTo(ProcessingOutcome.REVIEW_REQUIRED);
    assertThat(result.reasonCodes()).containsExactly("invalid-operation-date");
    var evidence = result.evidence();
    assertThat(evidence.has("operationDate")).isFalse();
    assertThat(evidence.path("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("1234.56"));
    assertThat(evidence.path("reportedState").asString()).isEqualTo("BOOKED");
    assertThat(evidence.path("sourceTrust").asString()).isEqualTo("UNVERIFIED");
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-004: evidence identity survives reprocessing within a tenant")
  void keysEvidenceByTenantAndSource() {
    // given
    var original = input(HTML, TENANT, "first");
    var reprocessed = input(HTML, TENANT, "second");
    var otherTenant = input(HTML, "other@example.test", "first");

    // when
    var first = uut.handle(original).getFirst().evidence();
    var second = uut.handle(reprocessed).getFirst().evidence();
    var other = uut.handle(otherTenant).getFirst().evidence();

    // then
    assertThat(first.path("evidenceId")).isEqualTo(second.path("evidenceId"))
        .isNotEqualTo(other.path("evidenceId"));
    assertThat(first.path("transferIdentityStatus").asString()).isEqualTo("REVIEW_REQUIRED");
    assertThat(first.has("transferId")).isFalse();
    assertThat(first.path("sourceTrust").asString()).isEqualTo("UNVERIFIED");
    assertThat(first.path("extractionConfidence").asString()).isEqualTo("HIGH");
  }

  private static ProcessingInput input(String html, String tenant, String processingId) {
    var payload = JsonNodeFactory.instance.objectNode()
        .put("sender", "Alert24 <alert@example.test>")
        .put("date", "2026-11-09T12:00:00Z")
        .put("contentType", "text/html")
        .put("content", html);
    return ProcessingInput.builder()
        .tenant(tenant)
        .processingId(processingId)
        .source(SourceRecordReference.builder().sourceId(SOURCE).build())
        .payload(payload)
        .build();
  }
}
