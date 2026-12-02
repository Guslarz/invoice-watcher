package com.guslarz.invoicewatcher.accountantmailprocessor.impl.service;

import com.guslarz.invoicewatcher.dao.eventprocessing.api.exception.ProcessingInfrastructureException;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.AccountantAddressDao;
import com.guslarz.invoicewatcher.eventprocessor.api.model.EventContract;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingInput;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingResultCandidate;
import com.guslarz.invoicewatcher.eventprocessor.api.service.ProcessingHandler;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AccountantMailHandler implements ProcessingHandler {

  public static final EventContract OUTPUT_CONTRACT =
      new EventContract("accountant.obligation.recognized", 1);

  private final AccountantAddressDao addresses;

  @Override
  public Set<String> reasonCodes() {
    return MonthlyStatementParser.REASON_CODES;
  }

  @Override
  public List<ProcessingResultCandidate> handle(ProcessingInput input) {
    var payload = input.payload();
    var sender = parseSender(payload.path("sender").asString(""));
    if (sender.isEmpty()
        || !findAccountantAddress(input.tenant()).filter(sender.get()::equalsIgnoreCase).isPresent()) {
      return List.of();
    }
    return MonthlyStatementParser.parse(
        payload.path("content").asString(""), payload.path("contentType").asString(""));
  }

  private Optional<String> findAccountantAddress(String tenant) {
    try {
      return addresses.findAccountantAddress(tenant);
    } catch (RuntimeException storageFailure) {
      throw new ProcessingInfrastructureException();
    }
  }

  private static Optional<String> parseSender(String from) {
    try {
      var parsed = InternetAddress.parse(from, true);
      if (parsed.length == 1 && !parsed[0].isGroup()) {
        parsed[0].validate();
        return Optional.of(parsed[0].getAddress());
      }
    } catch (AddressException invalidSender) {
      return Optional.empty();
    }
    return Optional.empty();
  }
}
