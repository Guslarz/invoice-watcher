package com.guslarz.invoicewatcher.accountantmailprocessor.impl.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.guslarz.invoicewatcher.dao.eventprocessing.api.exception.ProcessingInfrastructureException;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingInput;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingOutcome;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingResultCandidate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.JsonNodeFactory;

class AccountantMailHandlerTest {

  private static final String TENANT = "tenant@example.com";
  private static final String SENDER = "Księgowa <accountant@example.com>";
  private static final String PIT = """
      <tr><td>Podatek dochodowy (PIT-28)</td><td>2&nbsp;533,00</td>
      <td>20-11-2026</td><td>00 1111 XXXX</td></tr>
      """;
  private static final String VAT = """
      <tr><td>Podatek VAT (VAT-7)</td><td>5&nbsp;265,00</td>
      <td>25-11-2026</td><td></td></tr>
      """;
  private static final String ZUS = """
      <tr><td>RAZEM do wpłaty</td><td>2&nbsp;618,87</td>
      <td>20-11-2026</td><td>not-an-account-number</td></tr>
      """;
  private final AccountantMailHandler uut = new AccountantMailHandler(
      tenant -> TENANT.equals(tenant) ? Optional.of("accountant@example.com") : Optional.empty());

  @Test
  @DisplayName("ACCOUNTANT-MAIL-001: ignores unrelated tenants, senders and ordinary mail")
  void ignoresUnrelatedMail() {
    // given
    String body = statement(PIT + VAT, ZUS);

    // when
    var unknown = uut.handle(input("other@example.com", SENDER, body));
    var otherSender = uut.handle(input(TENANT, "other@example.com", body));
    var ambiguous = uut.handle(input(TENANT, SENDER + ", other@example.com", body));
    var ordinaryMail = uut.handle(input(TENANT, SENDER, "<p>Dzień dobry</p>"));

    // then
    assertThat(unknown).isEmpty();
    assertThat(otherSender).isEmpty();
    assertThat(ambiguous).isEmpty();
    assertThat(ordinaryMail).isEmpty();
  }

  @Test
  @DisplayName("ACCOUNTANT-MAIL-001: treats a failed address lookup as shared infrastructure")
  void defersOnSharedConfigurationFailure() {
    // given
    var uut = new AccountantMailHandler(tenant -> {
      throw new IllegalStateException("private provider details");
    });

    // when
    var failure = catchThrowable(() -> uut.handle(input(TENANT, SENDER, statement(PIT + VAT, ZUS))));

    // then
    assertThat(failure).isInstanceOf(ProcessingInfrastructureException.class)
        .hasNoCause().hasMessageNotContaining("private provider details");
  }

  @Test
  @DisplayName("ACCOUNTANT-MAIL-004: reviews a bad date and missing ZUS total, keeping the valid VAT")
  void preservesUnaffectedEntriesAndSupportedFields() {
    // given
    String body = statement(PIT.replace("20-11-2026", "31-11-2026") + VAT, "");

    // when
    var results = uut.handle(input(TENANT, SENDER, body));

    // then
    assertThat(results).hasSize(3);
    var pit = results.getFirst();
    assertThat(pit.reasonCodes()).containsExactly("invalid-due-date");
    assertThat(pit.evidence().path("amount").asDouble()).isEqualTo(2533.00);
    assertThat(pit.evidence().has("dueDate")).isFalse();
    assertThat(results.get(1).outcome()).isEqualTo(ProcessingOutcome.COMPLETED);
    assertThat(results.getLast().reasonCodes()).containsExactly("missing-entry");
  }

  @Test
  @DisplayName("ACCOUNTANT-MAIL-004: reviews duplicate candidates and unsupported layouts")
  void reportsAmbiguousAndUnsupportedStatements() {
    // given
    String duplicate = statement(PIT + PIT + VAT, ZUS);
    String unsupported = "<p>Miesiąc Październik 2026 został zamknięty.</p>";

    // when
    var duplicates = uut.handle(input(TENANT, SENDER, duplicate));
    var otherLayout = uut.handle(input(TENANT, SENDER, unsupported));

    // then
    var pit = duplicates.getFirst();
    assertThat(pit.reasonCodes()).containsExactly("ambiguous-entry");
    assertThat(pit.evidence().has("amount")).isFalse();
    assertThat(otherLayout).singleElement().satisfies(review -> {
      assertThat(review.outcome()).isEqualTo(ProcessingOutcome.REVIEW_REQUIRED);
      assertThat(review.reasonCodes()).containsExactly("unsupported-layout");
      assertThat(review.localId()).isEqualTo("statement");
    });
  }

  @Test
  @DisplayName("ACCOUNTANT-MAIL-006: absent, masked and invalid accounts leave results usable")
  void omitsUnavailableAccounts() {
    // given
    var input = input(TENANT, SENDER, statement(PIT + VAT, ZUS));

    // when
    var results = uut.handle(input);

    // then
    assertThat(results).hasSize(3).allMatch(result -> !result.evidence().has("recipientAccount"))
        .extracting(ProcessingResultCandidate::outcome).containsOnly(ProcessingOutcome.COMPLETED);
  }

  private static ProcessingInput input(String tenant, String from, String content) {
    var payload = JsonNodeFactory.instance.objectNode()
        .put("sender", from).put("content", content).put("contentType", "text/html");
    return ProcessingInput.builder().tenant(tenant).payload(payload).build();
  }

  private static String statement(String taxRows, String zusRows) {
    return """
        <p>1. Miesiąc Październik 2026 został zamknięty.</p>
        <table>
          <tr><td>Tytuł</td><td>Kwota</td><td>Termin płatności</td>
          <td>Numer mikrorachunku podatkowego</td></tr>
          {taxRows}
        </table>
        <p>Składki ZUS za miesiąc 10.2026</p>
        <table>
          <tr><td>Opłacane składki</td><td>Kwota składki</td><td>Termin płatności</td>
          <td>Indywidualny numer rachunku składkowego</td></tr>
          {zusRows}
        </table>
        """.replace("{taxRows}", taxRows).replace("{zusRows}", zusRows);
  }
}
