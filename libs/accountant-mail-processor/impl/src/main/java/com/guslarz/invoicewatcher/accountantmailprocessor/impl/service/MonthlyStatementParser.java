package com.guslarz.invoicewatcher.accountantmailprocessor.impl.service;

import com.guslarz.invoicewatcher.accountantmailprocessor.api.model.AccountantObligationEvidence;
import com.guslarz.invoicewatcher.accountantmailprocessor.api.model.AccountantObligationKind;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingOutcome;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingResultCandidate;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

@UtilityClass
class MonthlyStatementParser {

  private static final String UNSUPPORTED_LAYOUT = "unsupported-layout";
  private static final String MISSING_ENTRY = "missing-entry";
  private static final String AMBIGUOUS_ENTRY = "ambiguous-entry";
  private static final String INVALID_PERIOD = "invalid-period";
  private static final String INVALID_AMOUNT = "invalid-amount";
  private static final String INVALID_DUE_DATE = "invalid-due-date";
  static final Set<String> REASON_CODES = Set.of(
      UNSUPPORTED_LAYOUT, MISSING_ENTRY, AMBIGUOUS_ENTRY, INVALID_PERIOD, INVALID_AMOUNT,
      INVALID_DUE_DATE);

  private static final Pattern TAX_HEADING = Pattern.compile(
      "\\bmiesiąc ([^ ]+) ([^ ]+) został zamknięty\\b");
  private static final Pattern ZUS_HEADING = Pattern.compile(
      "\\bskładki zus za miesiąc ([^ ]+)");
  private static final Pattern TAX_PERIOD = Pattern.compile("[0-9]{4}");
  private static final Pattern ZUS_PERIOD = Pattern.compile("([0-9]{2})\\.([0-9]{4})");
  private static final Pattern AMOUNT = Pattern.compile(
      "(?:[0-9]{1,12}|[0-9]{1,3}(?: [0-9]{3}){1,3}),[0-9]{2}");
  private static final Pattern ACCOUNT = Pattern.compile("[0-9]{26}");
  private static final Pattern WHITESPACE = Pattern.compile("[\\p{Z}\\s]+");
  private static final Pattern DATE = Pattern.compile("[0-9]{2}-[0-9]{2}-[0-9]{4}");
  private static final DateTimeFormatter DATE_FORMAT =
      DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
  private static final List<String> MONTHS = List.of(
      "styczeń", "luty", "marzec", "kwiecień", "maj", "czerwiec",
      "lipiec", "sierpień", "wrzesień", "październik", "listopad", "grudzień");

  static List<ProcessingResultCandidate> parse(String body, String contentType) {
    if (!"text/html".equals(contentType)) {
      return recognizable(normalize(body)) ? List.of(statementReview()) : List.of();
    }
    var document = Jsoup.parse(body);
    if (!recognizable(normalize(document.text()))) {
      return List.of();
    }

    var tables = document.select("table").stream()
        .filter(table -> table.parent() != null && table.parent().closest("table") == null)
        .map(MonthlyStatementParser::tableRows)
        .toList();
    var headings = document.select("p").stream()
        .filter(p -> p.closest("table") == null)
        .map(p -> normalize(p.text()))
        .toList();
    var taxTables = tables.stream()
        .filter(rows -> headerIndex(rows, "tytuł") >= 0)
        .toList();
    var zusTables = tables.stream()
        .filter(rows -> headerIndex(rows, "opłacane składki") >= 0)
        .toList();
    if (taxTables.isEmpty() && zusTables.isEmpty()) {
      return List.of(statementReview());
    }

    var results = new ArrayList<ProcessingResultCandidate>();
    addTaxResults(results, taxTables, reportingPeriod(headings, TAX_HEADING));
    addZusResult(results, zusTables, reportingPeriod(headings, ZUS_HEADING));
    return List.copyOf(results);
  }

  private static boolean recognizable(String text) {
    return TAX_HEADING.matcher(text).find() || ZUS_HEADING.matcher(text).find()
        || text.contains("miesięczny wydruk zbiorczy");
  }

  private static void addTaxResults(
      List<ProcessingResultCandidate> results, List<List<Element>> tables, YearMonth period) {
    Columns columns = columns(tables, "tytuł", "kwota", "numer mikrorachunku podatkowego");
    if (columns == null) {
      results.add(sectionReview("tax", period));
      return;
    }
    var rows = tables.getFirst();
    var pit = matchingRows(rows, columns, "podatek dochodowy (pit-28)");
    var vat = matchingRows(rows, columns, "podatek vat (vat-7)");
    if (pit.isEmpty() && vat.isEmpty()) {
      var evidence = AccountantObligationEvidence.builder()
          .period(period)
          .sourceLocation("tax")
          .build();
      results.add(result("tax", evidence, List.of(MISSING_ENTRY)));
      return;
    }
    if (!pit.isEmpty()) {
      results.add(obligation("pit-28", AccountantObligationKind.PIT_28, period, columns, pit));
    }
    if (!vat.isEmpty()) {
      results.add(obligation("vat-7", AccountantObligationKind.VAT_7, period, columns, vat));
    }
  }

  private static void addZusResult(
      List<ProcessingResultCandidate> results, List<List<Element>> tables, YearMonth period) {
    Columns columns = columns(tables, "opłacane składki", "kwota składki",
        "indywidualny numer rachunku składkowego");
    if (columns == null) {
      results.add(sectionReview("zus", period));
      return;
    }
    var rows = matchingRows(tables.getFirst(), columns, "razem do wpłaty");
    results.add(obligation("zus", AccountantObligationKind.ZUS, period, columns, rows));
  }

  private static ProcessingResultCandidate obligation(
      String id, AccountantObligationKind kind, YearMonth period, Columns columns,
      List<Element> rows) {
    var evidence = AccountantObligationEvidence.builder()
        .kind(kind)
        .period(period)
        .currency("PLN")
        .sourceLocation(kind == AccountantObligationKind.ZUS ? "zus" : "tax");
    if (rows.size() != 1) {
      String reason = rows.isEmpty() ? MISSING_ENTRY : AMBIGUOUS_ENTRY;
      return result(id, evidence.build(), List.of(reason));
    }

    var row = rows.getFirst();
    if (row.childrenSize() != columns.width()) {
      return result(id, evidence.build(), List.of(UNSUPPORTED_LAYOUT));
    }
    BigDecimal amount = parseAmount(cell(row, columns.amount()));
    LocalDate dueDate = parseDate(cell(row, columns.dueDate()));
    var reasons = new ArrayList<String>();
    if (period == null) {
      reasons.add(INVALID_PERIOD);
    }
    if (amount == null) {
      reasons.add(INVALID_AMOUNT);
    }
    if (dueDate == null) {
      reasons.add(INVALID_DUE_DATE);
    }

    String account = cell(row, columns.account()).replace(" ", "");
    return result(id, evidence
        .sourceLocation((kind == AccountantObligationKind.ZUS ? "zus" : "tax") + "/" + id)
        .amount(amount)
        .dueDate(dueDate)
        .recipientAccount(ACCOUNT.matcher(account).matches() ? account : null)
        .build(), reasons);
  }

  private static List<Element> tableRows(Element table) {
    return table.select("tr").stream().filter(row -> row.closest("table") == table).toList();
  }

  private static List<Element> matchingRows(List<Element> rows, Columns columns, String title) {
    return rows.stream().skip(1).filter(row -> title.equals(cell(row, columns.title()))).toList();
  }

  private static int headerIndex(List<Element> rows, String header) {
    if (rows.isEmpty()) {
      return -1;
    }
    return headers(rows.getFirst()).indexOf(header);
  }

  private static List<String> headers(Element row) {
    return row.children().stream().map(cell -> normalize(cell.text())).toList();
  }

  private static Columns columns(
      List<List<Element>> tables, String titleHeader, String amountHeader, String accountHeader) {
    if (tables.size() != 1) {
      return null;
    }
    var headerRow = tables.getFirst().getFirst();
    var headers = headers(headerRow);
    int title = uniqueIndex(headers, titleHeader);
    if (title < 0 || hasSpannedCells(headerRow)) {
      return null;
    }
    return new Columns(title, uniqueIndex(headers, amountHeader),
        uniqueIndex(headers, "termin płatności"), uniqueIndex(headers, accountHeader),
        headers.size());
  }

  private static int uniqueIndex(List<String> headers, String name) {
    int index = headers.indexOf(name);
    return index == headers.lastIndexOf(name) ? index : -1;
  }

  private static String cell(Element row, int index) {
    if (index < 0 || index >= row.childrenSize()
        || hasSpannedCells(row) || row.child(index).selectFirst("table") != null) {
      return "";
    }
    return normalize(row.child(index).text());
  }

  private static boolean hasSpannedCells(Element row) {
    return row.children().stream()
        .anyMatch(cell -> cell.hasAttr("rowspan") || cell.hasAttr("colspan"));
  }

  private static YearMonth reportingPeriod(List<String> headings, Pattern pattern) {
    var periods = new ArrayList<YearMonth>();
    for (String heading : headings) {
      var match = pattern.matcher(heading);
      while (match.find()) {
        periods.add(pattern == TAX_HEADING
            ? taxPeriod(match.group(1), match.group(2)) : zusPeriod(match.group(1)));
      }
    }
    return periods.size() == 1 ? periods.getFirst() : null;
  }

  private static YearMonth taxPeriod(String month, String year) {
    int monthNumber = MONTHS.indexOf(month) + 1;
    if (monthNumber == 0 || !TAX_PERIOD.matcher(year).matches() || year.equals("0000")) {
      return null;
    }
    return YearMonth.of(Integer.parseInt(year), monthNumber);
  }

  private static YearMonth zusPeriod(String period) {
    var match = ZUS_PERIOD.matcher(period);
    if (!match.matches()) {
      return null;
    }
    int month = Integer.parseInt(match.group(1));
    int year = Integer.parseInt(match.group(2));
    return month >= 1 && month <= 12 && year > 0 ? YearMonth.of(year, month) : null;
  }

  private static BigDecimal parseAmount(String amount) {
    return AMOUNT.matcher(amount).matches()
        ? new BigDecimal(amount.replace(" ", "").replace(',', '.')) : null;
  }

  private static LocalDate parseDate(String date) {
    if (!DATE.matcher(date).matches()) {
      return null;
    }
    try {
      var parsed = LocalDate.parse(date, DATE_FORMAT);
      return parsed.getYear() > 0 ? parsed : null;
    } catch (DateTimeException invalidDate) {
      return null;
    }
  }

  private static String normalize(String value) {
    return WHITESPACE.matcher(value).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
  }

  private static ProcessingResultCandidate statementReview() {
    return sectionReview("statement", null);
  }

  private static ProcessingResultCandidate sectionReview(String section, YearMonth period) {
    var evidence = AccountantObligationEvidence.builder()
        .period(period)
        .sourceLocation(section)
        .build();
    return result(section, evidence, List.of(UNSUPPORTED_LAYOUT));
  }

  private static ProcessingResultCandidate result(
      String id, AccountantObligationEvidence evidence, List<String> reasons) {
    ObjectNode data = JsonNodeFactory.instance.objectNode();
    data.put("sourceLocation", evidence.sourceLocation());
    if (evidence.kind() != null) {
      data.put("kind", evidence.kind().name());
    }
    putText(data, "period", evidence.period());
    putText(data, "currency", evidence.currency());
    putText(data, "dueDate", evidence.dueDate());
    putText(data, "recipientAccount", evidence.recipientAccount());
    if (evidence.amount() != null) {
      data.put("amount", evidence.amount());
    }
    return ProcessingResultCandidate.builder()
        .localId(id)
        .contract(AccountantMailHandler.OUTPUT_CONTRACT)
        .method("accountant-html")
        .outcome(reasons.isEmpty() ? ProcessingOutcome.COMPLETED : ProcessingOutcome.REVIEW_REQUIRED)
        .reasonCodes(reasons)
        .evidence(data)
        .build();
  }

  private static void putText(ObjectNode data, String field, Object value) {
    if (value != null) {
      data.put(field, value.toString());
    }
  }

  private record Columns(int title, int amount, int dueDate, int account, int width) {}
}
