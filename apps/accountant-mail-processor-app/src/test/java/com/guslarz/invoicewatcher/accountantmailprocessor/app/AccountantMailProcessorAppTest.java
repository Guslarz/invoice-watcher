package com.guslarz.invoicewatcher.accountantmailprocessor.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.User;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.UserDaoService;
import com.guslarz.invoicewatcher.eventprocessor.kafka.service.ProcessorKafkaLifecycle;
import com.guslarz.invoicewatcher.testing.testcontainers.SharedTestcontainers;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.KafkaConsumer;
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
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class AccountantMailProcessorAppTest {

  private static final String TENANT = "tenant@example.com";
  private static final String TAX_ACCOUNT = "00111122223333444455556666";
  private static final String ZUS_ACCOUNT = "00999988887777666655554444";
  private static final String SOURCE = "imap-v1:" + "a".repeat(64);
  private static final String CORRECTED = "imap-v1:" + "b".repeat(64);
  private static final String INPUT = "all-mails";
  private static final String RESULTS = "accountant-mail.results";
  private static final String QUARANTINE = "accountant-mail.quarantine";
  private static final String REPLAY = "accountant-mail.replay";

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
  @DisplayName(
      "ACCOUNTANT-MAIL-002 ACCOUNTANT-MAIL-003 ACCOUNTANT-MAIL-005 ACCOUNTANT-MAIL-006 EVENT-015:"
          + " publishes the decoded statement once across restart")
  void publishesObligationsOnceAcrossRestart(CapturedOutput diagnostics) throws Exception {
    // given
    try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()));
        var producer = new KafkaProducer<>(
            Map.of("bootstrap.servers", KAFKA.getBootstrapServers()),
            new StringSerializer(), new StringSerializer());
        var consumer = new KafkaConsumer<>(
            Map.of("bootstrap.servers", KAFKA.getBootstrapServers()),
            new StringDeserializer(), new StringDeserializer())) {
      var resultPartition = new TopicPartition(RESULTS, 0);
      consumer.assign(List.of(resultPartition));
      consumer.seekToBeginning(List.of(resultPartition));
      String original = ingestedMail(SOURCE);

      // when
      try (var uut = startProcessor()) {
        uut.getBean(UserDaoService.class).upsertUserByName(User.builder()
            .name(TENANT)
            .accountantAddress("accountant@example.com")
            .scanConfigs(List.of())
            .build());
        send(producer, original);
        awaitResults(admin, resultPartition, 3);
      }
      try (var uut = startProcessor()) {
        assertThat(uut.isActive()).isTrue();
        send(producer, original);
        send(producer, ingestedMail(CORRECTED));
        awaitResults(admin, resultPartition, 6);
      }
      var results = readResults(consumer);

      // then
      assertThat(results).hasSize(6).allSatisfy(result -> {
        assertThat(result.path("eventType").asString()).isEqualTo("accountant.obligation.recognized");
        assertThat(result.path("schemaVersion").asInt()).isEqualTo(1);
        assertThat(result.at("/payload/outcome").asString()).isEqualTo("COMPLETED");
        assertThat(result.at("/payload/processingVersion").asString()).isEqualTo("v1");
        assertThat(result.toString()).doesNotContain("payments.example.invalid", "<table");
      });
      var bySource = results.stream().collect(
          Collectors.groupingBy(result -> result.at("/payload/sourceRefs/0/sourceId").asString()));
      assertThat(bySource).containsOnlyKeys(SOURCE, CORRECTED);
      for (var group : bySource.values()) {
        assertThat(group).hasSize(3);
        assertObligation(group, "PIT_28", "2533.00", "2026-11-20", TAX_ACCOUNT);
        assertObligation(group, "VAT_7", "5265.00", "2026-11-25", TAX_ACCOUNT);
        assertObligation(group, "ZUS", "2618.87", "2026-11-20", ZUS_ACCOUNT);
      }
      assertThat(results.stream().map(result -> result.at("/payload/resultId").asString()).toList())
          .doesNotHaveDuplicates();
      assertThat(diagnostics.getAll()).doesNotContain(TAX_ACCOUNT, ZUS_ACCOUNT, "token=synthetic");
    }
  }

  @Test
  @DisplayName("ACCOUNTANT-MAIL-007 ACCOUNTANT-MAIL-008: readiness follows the Kafka listener")
  void reportsListenerAvailabilityWithoutFailingLiveness() throws Exception {
    // given
    try (var uut = startProcessor(); var client = HttpClient.newHttpClient()) {
      var server = Objects.requireNonNull(((WebServerApplicationContext) uut).getWebServer());
      int port = server.getPort();
      var lifecycle = uut.getBean(ProcessorKafkaLifecycle.class);
      final var initialReadiness = get(client, port, "/actuator/health/readiness");
      final var discovery = get(client, port, "/actuator");

      // when
      lifecycle.stop();
      final var stoppedReadiness = get(client, port, "/actuator/health/readiness");
      final var stoppedLiveness = get(client, port, "/actuator/health/liveness");
      lifecycle.start();
      final var restartedReadiness = get(client, port, "/actuator/health/readiness");
      stopStageListener(lifecycle);
      final var stoppedListenerReadiness = get(client, port, "/actuator/health/readiness");
      final var stoppedListenerLiveness = get(client, port, "/actuator/health/liveness");

      // then
      assertProbe(initialReadiness, 200, "UP");
      assertThat(discovery.statusCode()).isEqualTo(200);
      assertThat(mapper.readTree(discovery.body()).path("_links").propertyNames())
          .containsExactlyInAnyOrder("self", "health", "health-path");
      assertProbe(stoppedReadiness, 503, "DOWN");
      assertProbe(stoppedLiveness, 200, "UP");
      assertProbe(restartedReadiness, 200, "UP");
      assertThat(lifecycle.isRunning()).isTrue();
      assertProbe(stoppedListenerReadiness, 503, "DOWN");
      assertProbe(stoppedListenerLiveness, 200, "UP");
    }
  }

  private static void stopStageListener(ProcessorKafkaLifecycle lifecycle) {
    // The production lifecycle owns the containers. Stop its child directly to simulate
    // a listener stopping while the enclosing lifecycle remains started.
    var containers = (Map<?, ?>) ReflectionTestUtils.getField(lifecycle, "containers");
    assertThat(containers).isNotNull();
    var stage = (ConcurrentMessageListenerContainer<?, ?>) containers.get("accountant-mail");
    assertThat(stage).isNotNull();
    stage.getContainers().getFirst().stop();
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
    return new SpringApplicationBuilder(AccountantMailProcessorApp.class).run(
        "--server.port=0",
        "--invoice-watcher.accountant-mail-processor.input-topic=" + INPUT,
        "--invoice-watcher.accountant-mail-processor.result-topic=" + RESULTS,
        "--invoice-watcher.accountant-mail-processor.quarantine-topic=" + QUARANTINE,
        "--invoice-watcher.accountant-mail-processor.replay-topic=" + REPLAY,
        "--invoice-watcher.event-processor.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers(),
        "--invoice-watcher.event-processor.kafka.offset-reset=earliest",
        "--invoice-watcher.secret.aes.key=" + "A".repeat(43) + "=",
        "--invoice-watcher.user-configuration.dao.mode=jpa",
        "--invoice-watcher.user-configuration.dao.jpa.data-source.basic.url=jdbc:h2:file:"
            + database.resolve("users"),
        "--invoice-watcher.user-configuration.dao.jpa.data-source.basic.driver=org.h2.Driver",
        "--invoice-watcher.user-configuration.dao.jpa.ddl-auto=update",
        "--invoice-watcher.user-configuration.dao.jpa.dialect=org.hibernate.dialect.H2Dialect",
        "--invoice-watcher.event-processing.dao.mode=jpa",
        "--invoice-watcher.event-processing.dao.jpa.data-source.basic.url=jdbc:h2:file:"
            + database.resolve("processing"),
        "--invoice-watcher.event-processing.dao.jpa.data-source.basic.driver=org.h2.Driver",
        "--invoice-watcher.event-processing.dao.jpa.ddl-auto=update",
        "--invoice-watcher.event-processing.dao.jpa.dialect=org.hibernate.dialect.H2Dialect");
  }

  private String ingestedMail(String sourceId) throws Exception {
    try (var in = getClass().getResourceAsStream("/accountant-statement.eml")) {
      var message = new MimeMessage(Session.getInstance(new Properties()), in);
      var envelope = mapper.createObjectNode().put("eventType", "mail.ingested")
          .put("schemaVersion", 1);
      envelope.putObject("payload")
          .put("sourceId", sourceId)
          .put("title", message.getSubject())
          .put("date", message.getSentDate().toInstant().toString())
          .put("sender", message.getFrom()[0].toString())
          .put("contentType", "text/html")
          .put("content", (String) message.getContent());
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
      assertThat(results).hasSize(6);
    });
    return results;
  }

  private static void assertObligation(
      List<JsonNode> results, String kind, String amount, String dueDate, String account) {
    assertThat(results.stream().map(result -> result.at("/payload/evidence"))
        .filter(evidence -> kind.equals(evidence.path("kind").asString())).toList())
        .singleElement().satisfies(evidence -> {
          assertThat(evidence.path("kind").isString()).isTrue();
          assertThat(evidence.path("period").asString()).isEqualTo("2026-10");
          assertThat(evidence.path("amount").decimalValue()).isEqualByComparingTo(
              new BigDecimal(amount));
          assertThat(evidence.path("currency").asString()).isEqualTo("PLN");
          assertThat(evidence.path("dueDate").asString()).isEqualTo(dueDate);
          assertThat(evidence.path("recipientAccount").asString()).isEqualTo(account);
          assertThat(evidence.path("sourceLocation").asString()).isNotBlank();
        });
  }
}
