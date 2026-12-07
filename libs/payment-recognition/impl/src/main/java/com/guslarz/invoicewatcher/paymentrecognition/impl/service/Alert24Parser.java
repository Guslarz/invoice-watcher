package com.guslarz.invoicewatcher.paymentrecognition.impl.service;

import com.guslarz.invoicewatcher.paymentrecognition.api.model.PaymentEvidence;
import com.guslarz.invoicewatcher.paymentrecognition.api.model.PaymentExtractionConfidence;
import com.guslarz.invoicewatcher.paymentrecognition.api.model.PaymentReportedState;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

@UtilityClass
class Alert24Parser {

  private static final String BANK = "erste bank polska s.a.";
  private static final String DEBIT = "stan twojego konta zmniejszył się o";
  private static final String DETAILS = "szczegóły:";
  private static final String NOTIFICATION_ID = "identyfikator wiadomości:";
  private static final String AMOUNT_LABEL = "ile:";
  private static final String OPERATION_DATE_LABEL = "kiedy:";
  private static final String BOOKING_DATE_LABEL = "data księgowania:";
  private static final String SOURCE_ACCOUNT_LABEL = "z konta:";
  private static final String RECIPIENT_ACCOUNT_LABEL = "do kogo:";
  private static final String RECIPIENT_NAME_LABEL = "odbiorca:";
  private static final String PAYMENT_TITLE_LABEL = "tytuł:";
  private static final Set<String> DETAIL_LABELS = Set.of(AMOUNT_LABEL, OPERATION_DATE_LABEL,
      BOOKING_DATE_LABEL, SOURCE_ACCOUNT_LABEL, RECIPIENT_ACCOUNT_LABEL, RECIPIENT_NAME_LABEL,
      PAYMENT_TITLE_LABEL);

  private static final String UNSUPPORTED_LAYOUT = "unsupported-layout";
  private static final String INVALID_AMOUNT = "invalid-amount";
  private static final String INVALID_CURRENCY = "invalid-currency";
  private static final String CONFLICTING_AMOUNT = "conflicting-amount";
  private static final String INVALID_OPERATION_DATE = "invalid-operation-date";
  private static final String INVALID_BOOKING_DATE = "invalid-booking-date";
  static final Set<String> REASON_CODES = Set.of(UNSUPPORTED_LAYOUT, INVALID_AMOUNT, INVALID_CURRENCY,
      CONFLICTING_AMOUNT, INVALID_OPERATION_DATE, INVALID_BOOKING_DATE);

  private static final Pattern WHITESPACE = Pattern.compile("[\\p{Z}\\s]+");
  private static final Pattern AMOUNT = Pattern.compile(
      "(?:[0-9]{1,12}|[0-9]{1,3}(?: [0-9]{3}){1,3}),[0-9]{2}");
  private static final Pattern ACCOUNT = Pattern.compile("[0-9]{26}");
  private static final Pattern DATE = Pattern.compile("[0-9]{2}-[0-9]{2}-[0-9]{4}");
  private static final Pattern MESSAGE_ID = Pattern.compile("-?[0-9]{1,30}");
  private static final DateTimeFormatter DATE_FORMAT =
      DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);

  static Extraction parse(String body, String contentType) {
    var document = "text/html".equals(contentType) ? Jsoup.parse(body) : null;
    String text = key(document == null ? body : document.text());
    if (!text.contains(BANK) || !text.contains(DEBIT)
        || !(text.contains(DETAILS) || text.contains(NOTIFICATION_ID))) {
      return null;
    }

    var evidence = PaymentEvidence.builder();
    if (document == null) {
      return new Extraction(evidence.extractionConfidence(PaymentExtractionConfidence.PARTIAL),
          List.of(UNSUPPORTED_LAYOUT));
    }

    var fields = readDetails(document);
    var headings = document.select("h1, h2, h3, h4, h5, h6").stream().map(Element::text)
        .map(Alert24Parser::stripWhitespace).filter(heading -> key(heading).startsWith(DEBIT))
        .toList();
    String heading = unique(headings);
    var reasons = new ArrayList<String>();
    if (heading == null || !text.contains(DETAILS)
        || !(fields.containsKey(RECIPIENT_ACCOUNT_LABEL)
            || fields.containsKey(RECIPIENT_NAME_LABEL))) {
      reasons.add(UNSUPPORTED_LAYOUT);
    }

    var transaction = readMoney(field(fields, AMOUNT_LABEL));
    var amount = transaction.amount();
    var currency = transaction.currency();
    if (amount == null) {
      reasons.add(INVALID_AMOUNT);
    }
    if (currency == null) {
      reasons.add(INVALID_CURRENCY);
    }

    String headingAmount = heading == null ? "" : heading.substring(DEBIT.length()).strip();
    headingAmount = headingAmount.replaceFirst("\\.$", "").strip();
    if (!headingAmount.isEmpty()) {
      var headingMoney = readMoney(headingAmount);
      if (headingMoney.amount() == null) {
        if (!reasons.contains(UNSUPPORTED_LAYOUT)) {
          reasons.add(UNSUPPORTED_LAYOUT);
        }
      }
      boolean amountConflict = headingMoney.amount() != null
          && amount != null && !amount.equals(headingMoney.amount());
      boolean currencyConflict = headingMoney.currency() != null
          && currency != null && !currency.equals(headingMoney.currency());
      if (amountConflict || currencyConflict) {
        reasons.add(CONFLICTING_AMOUNT);
      }
      if (amountConflict) {
        amount = null;
      }
      if (currencyConflict) {
        currency = null;
      }
    }

    var operationDate = parseDate(field(fields, OPERATION_DATE_LABEL));
    var bookingDate = parseDate(field(fields, BOOKING_DATE_LABEL));
    if (operationDate == null) {
      reasons.add(INVALID_OPERATION_DATE);
    }
    if (bookingDate == null) {
      reasons.add(INVALID_BOOKING_DATE);
    }

    return new Extraction(evidence
        .reportedState(heading != null && bookingDate != null ? PaymentReportedState.BOOKED : null)
        .amount(amount)
        .currency(currency)
        .operationDate(operationDate)
        .bookingDate(bookingDate)
        .sourceAccount(parseAccount(field(fields, SOURCE_ACCOUNT_LABEL)))
        .recipientAccount(parseAccount(field(fields, RECIPIENT_ACCOUNT_LABEL)))
        .recipientName(field(fields, RECIPIENT_NAME_LABEL))
        .paymentTitle(field(fields, PAYMENT_TITLE_LABEL))
        .notificationId(notificationId(document))
        .extractionConfidence(reasons.isEmpty()
            ? PaymentExtractionConfidence.HIGH : PaymentExtractionConfidence.PARTIAL), reasons);
  }

  private static Map<String, List<String>> readDetails(Element document) {
    Map<String, List<String>> fields = new HashMap<>();
    for (var row : document.select("tr")) {
      var cells = row.children();
      // Alert24's responsive table can add an empty cell before the label.
      int labelIndex = cells.size() == 3 && cells.getFirst().text().isBlank() ? 1 : 0;
      if (cells.size() != labelIndex + 2
          || !cells.get(labelIndex).is("th, td") || !cells.getLast().is("th, td")) {
        continue;
      }
      String label = key(cells.get(labelIndex).text());
      if (DETAIL_LABELS.contains(label)) {
        String value = stripWhitespace(cells.getLast().text());
        fields.computeIfAbsent(label, unused -> new ArrayList<>()).add(value);
      }
    }
    return fields;
  }

  private static String field(Map<String, List<String>> fields, String label) {
    return unique(fields.getOrDefault(label, List.of()));
  }

  private static String unique(List<String> values) {
    return values.size() == 1 && !values.getFirst().isBlank() ? values.getFirst() : null;
  }

  private static String notificationId(Element document) {
    var candidates = document.select("p").stream().map(Element::text)
        .map(Alert24Parser::stripWhitespace).filter(text -> key(text).startsWith(NOTIFICATION_ID))
        .map(text -> text.substring(NOTIFICATION_ID.length()).strip())
        .toList();
    String value = unique(candidates);
    return value != null && MESSAGE_ID.matcher(value).matches() ? value : null;
  }

  private static Money readMoney(String value) {
    if (value == null) {
      return new Money(null, null);
    }
    int separator = value.lastIndexOf(' ');
    if (separator < 0) {
      return new Money(parseAmount(value), null);
    }
    // A grouped decimal without a currency still reports an amount.
    if (AMOUNT.matcher(value).matches()) {
      return new Money(parseAmount(value), null);
    }
    return new Money(parseAmount(value.substring(0, separator)),
        parseCurrency(value.substring(separator + 1)));
  }

  private static BigDecimal parseAmount(String value) {
    if (!AMOUNT.matcher(value).matches()) {
      return null;
    }
    var amount = new BigDecimal(value.replace(" ", "").replace(',', '.'));
    return amount.signum() > 0 ? amount : null;
  }

  private static String parseCurrency(String value) {
    try {
      return Currency.getInstance(value).getCurrencyCode();
    } catch (IllegalArgumentException invalidCurrency) {
      return null;
    }
  }

  private static LocalDate parseDate(String value) {
    if (value == null || !DATE.matcher(value).matches()) {
      return null;
    }
    try {
      var date = LocalDate.parse(value, DATE_FORMAT);
      return date.getYear() > 0 ? date : null;
    } catch (DateTimeException invalidDate) {
      return null;
    }
  }

  private static String parseAccount(String value) {
    if (value == null) {
      return null;
    }
    String account = value.replace(" ", "");
    return ACCOUNT.matcher(account).matches() ? account : null;
  }

  private static String key(String value) {
    return stripWhitespace(value).toLowerCase(Locale.ROOT);
  }

  private static String stripWhitespace(String value) {
    return WHITESPACE.matcher(value).replaceAll(" ").strip();
  }

  record Extraction(PaymentEvidence.PaymentEvidenceBuilder evidence, List<String> reasons) {}

  private record Money(BigDecimal amount, String currency) {}
}
