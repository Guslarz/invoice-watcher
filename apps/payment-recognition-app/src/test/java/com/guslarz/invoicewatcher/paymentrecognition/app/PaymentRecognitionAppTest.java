package com.guslarz.invoicewatcher.paymentrecognition.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.guslarz.invoicewatcher.dao.eventprocessing.api.service.ProcessingDao;
import com.guslarz.invoicewatcher.eventprocessor.kafka.service.ProcessorKafkaLifecycle;
import com.guslarz.invoicewatcher.testing.testcontainers.SharedTestcontainers;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class PaymentRecognitionAppTest {

  private static final String TENANT = "tenant@example.com";
  private static final String SOURCE_ACCOUNT = "00111122223333444455556666";
  private static final String RECIPIENT_ACCOUNT = "00999988887777666655554444";
  private static final String GROUP = "invoice-processor-payment-recognition";
  private static final String SOURCE = "imap-v1:" + "a".repeat(64);
  private static final String OTHER_OCCURRENCE = "imap-v1:" + "b".repeat(64);
  private static final String INPUT = "all-mails";
  private static final String RESULTS = "payment-recognition.results";
  private static final String QUARANTINE = "payment-recognition.quarantine";
  private static final String REPLAY = "payment-recognition.replay";

  @Container private static final KafkaContainer KAFKA = SharedTestcontainers.kafka();

  @TempDir private Path database;

  private final JsonMapper mapper = JsonMapper.builder().build();

  @BeforeAll
  static void prepareTopics() throws Exception {
    try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
      admin.createTopics(List.of(topic(INPUT), topic(RESULTS), topic(QUARANTINE), topic(REPLAY)))
          .all().get(15, TimeUnit.SECONDS);
    }
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-001 PAYMENT-RECOGNITION-002 PAYMENT-RECOGNITION-004:"
      + " emits Alert24 evidence once per source across restart and replay")
  void publishesEvidenceOncePerSourceAcrossRestart(CapturedOutput diagnostics) throws Exception {
    // given
    try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()));
        var producer = new KafkaProducer<>(
            Map.of("bootstrap.servers", KAFKA.getBootstrapServers()),
            new StringSerializer(), new StringSerializer());
        var consumer = new KafkaConsumer<>(
            Map.of("bootstrap.servers", KAFKA.getBootstrapServers()),
            new StringDeserializer(), new StringDeserializer())) {
      var inputPartition = new TopicPartition(INPUT, 0);
      var resultPartition = new TopicPartition(RESULTS, 0);
      consumer.assign(List.of(resultPartition));
      consumer.seekToBeginning(List.of(resultPartition));
      String original = ingestedMail(SOURCE);

      // when
      try (var uut = startProcessor()) {
        assertThat(uut.isActive()).isTrue();
        send(producer, original);
        awaitInputCommit(admin, inputPartition, 1);
        awaitResults(admin, resultPartition, 1);
        var processing = uut.getBean(ProcessingDao.class);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(
            () -> assertThat(processing.pending("payment-recognition", 1)).isEmpty());
      }
      admin.alterConsumerGroupOffsets(GROUP, Map.of(inputPartition, new OffsetAndMetadata(0)))
          .all().get(15, TimeUnit.SECONDS);
      try (var uut = startProcessor()) {
        assertThat(uut.isActive()).isTrue();
        send(producer, original);
        send(producer, ingestedMail(OTHER_OCCURRENCE));
        awaitInputCommit(admin, inputPartition, 3);
        awaitResults(admin, resultPartition, 2);
      }
      var results = readResults(consumer);

      // then
      assertThat(results).hasSize(2).allSatisfy(this::assertEvidence);
      assertThat(results.stream().map(result -> result.at("/payload/sourceRefs/0/sourceId").asString()))
          .containsExactlyInAnyOrder(SOURCE, OTHER_OCCURRENCE);
      assertThat(results.stream().map(result -> result.at("/payload/evidence/evidenceId").asString()))
          .doesNotHaveDuplicates();
      assertThat(diagnostics.getAll()).doesNotContain(
          SOURCE_ACCOUNT, RECIPIENT_ACCOUNT, "Przykładowy Odbiorca", "FV/2026/42");
    }
  }

  @Test
  @DisplayName("PAYMENT-RECOGNITION-005: readiness follows the Kafka listener")
  void reportsListenerAvailabilityWithoutFailingLiveness() throws Exception {
    // given
    try (var uut = startProcessor(); var client = HttpClient.newHttpClient()) {
      var server = Objects.requireNonNull(((WebServerApplicationContext) uut).getWebServer());
      int port = server.getPort();
      var lifecycle = uut.getBean(ProcessorKafkaLifecycle.class);
      final var initialReadiness = get(client, port, "/actuator/health/readiness");

      // when
      lifecycle.stop();
      final var stoppedReadiness = get(client, port, "/actuator/health/readiness");
      final var stoppedLiveness = get(client, port, "/actuator/health/liveness");
      lifecycle.start();
      final var restartedReadiness = get(client, port, "/actuator/health/readiness");

      // then
      assertProbe(initialReadiness, 200, "UP");
      assertProbe(stoppedReadiness, 503, "DOWN");
      assertProbe(stoppedLiveness, 200, "UP");
      assertProbe(restartedReadiness, 200, "UP");
    }
  }

  private static HttpResponse<String> get(HttpClient client, int port, String path) throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
        .timeout(Duration.ofSeconds(5))
        .GET()
        .build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private void assertProbe(HttpResponse<String> response, int statusCode, String status) {
    assertThat(response.statusCode()).isEqualTo(statusCode);
    assertThat(mapper.readTree(response.body()))
        .isEqualTo(mapper.createObjectNode().put("status", status));
  }

  private ConfigurableApplicationContext startProcessor() {
    return new SpringApplicationBuilder(PaymentRecognitionApp.class).run(
        "--server.port=0",
        "--invoice-watcher.payment-recognition.input-topic=" + INPUT,
        "--invoice-watcher.payment-recognition.result-topic=" + RESULTS,
        "--invoice-watcher.payment-recognition.quarantine-topic=" + QUARANTINE,
        "--invoice-watcher.payment-recognition.replay-topic=" + REPLAY,
        "--invoice-watcher.event-processor.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers(),
        "--invoice-watcher.event-processor.kafka.offset-reset=earliest",
        "--invoice-watcher.event-processing.dao.mode=jpa",
        "--invoice-watcher.event-processing.dao.jpa.data-source.basic.url=jdbc:h2:file:"
            + database.resolve("processing"),
        "--invoice-watcher.event-processing.dao.jpa.data-source.basic.driver=org.h2.Driver",
        "--invoice-watcher.event-processing.dao.jpa.ddl-auto=update",
        "--invoice-watcher.event-processing.dao.jpa.dialect=org.hibernate.dialect.H2Dialect");
  }

  private String ingestedMail(String sourceId) throws Exception {
    try (var in = getClass().getResourceAsStream("/alert24-booked.html")) {
      var envelope = mapper.createObjectNode().put("eventType", "mail.ingested")
          .put("schemaVersion", 1);
      var payload = envelope.putObject("payload")
          .put("sourceId", sourceId)
          .put("title", "Alert24")
          .put("date", "2026-11-02T15:00:00Z")
          .put("sender", "Alert24 <alert@example.test>")
          .put("contentType", "text/html")
          .put("content", new String(in.readAllBytes(), StandardCharsets.UTF_8));
      payload.putObject("attachmentManifest").putArray("attachments")
          .addObject().put("objectRef", "https://assets.example.invalid/ignored.pdf");
      return mapper.writeValueAsString(envelope);
    }
  }

  private static void send(KafkaProducer<String, String> producer, String value) throws Exception {
    producer.send(new ProducerRecord<>(INPUT, TENANT, value)).get(15, TimeUnit.SECONDS);
  }

  private static NewTopic topic(String name) {
    String maxMessageBytes = switch (name) {
      case QUARANTINE -> "4194304";
      case REPLAY -> "2097152";
      default -> "1048588";
    };
    return new NewTopic(name, 1, (short) 1).configs(Map.of(
        "cleanup.policy", "delete",
        "retention.ms", "604800000",
        "retention.bytes", "-1",
        "max.message.bytes", maxMessageBytes));
  }

  private static void awaitResults(Admin admin, TopicPartition partition, int count) {
    await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
      var offsets = admin.listOffsets(Map.of(partition, OffsetSpec.latest()))
          .all().get(5, TimeUnit.SECONDS);
      assertThat(offsets.get(partition).offset()).isEqualTo(count);
    });
  }

  private List<JsonNode> readResults(KafkaConsumer<String, String> consumer) {
    List<JsonNode> results = new ArrayList<>();
    await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
      for (var record : consumer.poll(Duration.ofMillis(200))) {
        assertThat(record.key()).isEqualTo(TENANT);
        results.add(mapper.readTree(record.value()));
      }
      assertThat(results).hasSize(2);
    });
    return results;
  }

  private static void awaitInputCommit(Admin admin, TopicPartition partition, int count) {
    await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
      var offsets = admin.listConsumerGroupOffsets(GROUP).partitionsToOffsetAndMetadata()
          .get(5, TimeUnit.SECONDS);
      assertThat(offsets).containsKey(partition);
      assertThat(offsets.get(partition).offset()).isEqualTo(count);
    });
  }

  private void assertEvidence(JsonNode result) {
    assertThat(result.path("eventType").asString()).isEqualTo("payment.evidence.recognized");
    assertThat(result.path("schemaVersion").asInt()).isEqualTo(1);
    assertThat(result.at("/payload/outcome").asString()).isEqualTo("COMPLETED");
    assertThat(result.at("/payload/processingVersion").asString()).isEqualTo("v1");
    assertThat(result.at("/payload/sourceRefs/0/topic").asString()).isEqualTo(INPUT);
    var evidence = result.at("/payload/evidence");
    assertThat(evidence.path("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("1234.56"));
    assertThat(evidence.path("currency").asString()).isEqualTo("PLN");
    assertThat(evidence.path("reportedState").asString()).isEqualTo("BOOKED");
    assertThat(evidence.path("operationDate").asString()).isEqualTo("2026-11-01");
    assertThat(evidence.path("bookingDate").asString()).isEqualTo("2026-11-02");
    assertThat(evidence.path("sourceAccount").asString()).isEqualTo(SOURCE_ACCOUNT);
    assertThat(evidence.path("recipientAccount").asString()).isEqualTo(RECIPIENT_ACCOUNT);
    assertThat(evidence.path("recipientName").asString()).isEqualTo("Przykładowy Odbiorca");
    assertThat(evidence.path("paymentTitle").asString()).isEqualTo("FV/2026/42");
    assertThat(evidence.path("notificationId").asString()).isEqualTo("-1234567890");
    assertThat(evidence.path("extractionConfidence").asString()).isEqualTo("HIGH");
    assertThat(evidence.path("sourceTrust").asString()).isEqualTo("UNVERIFIED");
    assertThat(evidence.path("transferIdentityStatus").asString()).isEqualTo("REVIEW_REQUIRED");
    assertThat(result.toString()).doesNotContain("87654", "assets.example.invalid", "<table");
  }
}
