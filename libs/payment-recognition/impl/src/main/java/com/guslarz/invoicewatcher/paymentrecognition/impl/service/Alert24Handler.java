package com.guslarz.invoicewatcher.paymentrecognition.impl.service;

import com.guslarz.invoicewatcher.eventprocessor.api.model.EventContract;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingInput;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingOutcome;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingResultCandidate;
import com.guslarz.invoicewatcher.eventprocessor.api.service.ProcessingHandler;
import com.guslarz.invoicewatcher.paymentrecognition.api.model.PaymentEvidence;
import com.guslarz.invoicewatcher.paymentrecognition.api.model.PaymentExtractionConfidence;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

@Component
public class Alert24Handler implements ProcessingHandler {

  public static final EventContract OUTPUT_CONTRACT = new EventContract("payment.evidence.recognized", 1);

  @Override
  public Set<String> reasonCodes() {
    return Alert24Parser.REASON_CODES;
  }

  @Override
  public List<ProcessingResultCandidate> handle(ProcessingInput input) {
    var payload = input.payload();
    var extraction = Alert24Parser.parse(
        payload.path("content").asString(""), payload.path("contentType").asString(""));
    if (extraction == null) {
      return List.of();
    }

    var evidence = extraction.evidence().evidenceId(evidenceId(input)).build();
    var outcome = evidence.extractionConfidence() == PaymentExtractionConfidence.HIGH
        ? ProcessingOutcome.COMPLETED : ProcessingOutcome.REVIEW_REQUIRED;
    return List.of(ProcessingResultCandidate.builder()
        .localId("alert24")
        .contract(OUTPUT_CONTRACT)
        .method("erste-alert24-html")
        .outcome(outcome)
        .reasonCodes(extraction.reasons())
        .evidence(serialize(evidence))
        .build());
  }

  private static String evidenceId(ProcessingInput input) {
    // The processor validates sourceId as a fixed-format IMAP identifier without NULs.
    String identity = input.tenant() + "\0" + input.source().sourceId();
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256")
          .digest(identity.getBytes(StandardCharsets.UTF_8));
      return "payment-evidence-v1:" + HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException unavailable) {
      throw new IllegalStateException("SHA-256 unavailable", unavailable);
    }
  }

  private static ObjectNode serialize(PaymentEvidence evidence) {
    var data = JsonNodeFactory.instance.objectNode()
        .put("evidenceId", evidence.evidenceId())
        .put("extractionConfidence", evidence.extractionConfidence().name())
        .put("sourceTrust", PaymentEvidence.SOURCE_TRUST)
        .put("transferIdentityStatus", PaymentEvidence.TRANSFER_IDENTITY_STATUS);
    if (evidence.amount() != null) {
      data.put("amount", evidence.amount());
    }
    putText(data, "reportedState", evidence.reportedState());
    putText(data, "currency", evidence.currency());
    putText(data, "operationDate", evidence.operationDate());
    putText(data, "bookingDate", evidence.bookingDate());
    putText(data, "sourceAccount", evidence.sourceAccount());
    putText(data, "recipientAccount", evidence.recipientAccount());
    putText(data, "recipientName", evidence.recipientName());
    putText(data, "paymentTitle", evidence.paymentTitle());
    putText(data, "notificationId", evidence.notificationId());
    return data;
  }

  private static void putText(ObjectNode data, String field, Object value) {
    if (value != null) {
      data.put(field, value.toString());
    }
  }
}
