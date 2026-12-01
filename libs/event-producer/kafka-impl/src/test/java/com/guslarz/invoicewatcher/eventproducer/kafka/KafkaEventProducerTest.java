package com.guslarz.invoicewatcher.eventproducer.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.guslarz.invoicewatcher.eventproducer.api.Event;
import com.guslarz.invoicewatcher.eventproducer.api.EventDeliveryException;
import com.guslarz.invoicewatcher.eventproducer.api.EventEnvelope;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaEventProducerTest {

  @Mock
  private SendResult<String, Object> sendResult;

  @Mock
  private KafkaTemplate<String, Object> kafkaTemplate;

  private KafkaEventProducer uut;

  @BeforeEach
  void setUp() {
    uut = new KafkaEventProducer(kafkaTemplate, new KafkaEventProducerProperties("unused:9092"));
  }

  @Test
  @DisplayName("EVENT-011: returns once the broker confirms the event")
  void returnsWhenConfirmed() {
    // given
    when(kafkaTemplate.send(any(ProducerRecord.class)))
        .thenReturn(CompletableFuture.completedFuture(sendResult));

    // when
    Throwable thrown = catchThrowable(() -> uut.send("all-mails", event()));

    // then
    assertThat(thrown).isNull();
  }

  @Test
  @DisplayName(
      "EVENT-012: throws EventDeliveryException when the broker does not confirm the event")
  void throwsWhenNotConfirmed() {
    // given
    TimeoutException cause = new TimeoutException("delivery timed out");
    when(kafkaTemplate.send(any(ProducerRecord.class)))
        .thenReturn(CompletableFuture.failedFuture(cause));

    // when
    Throwable thrown = catchThrowable(() -> uut.send("all-mails", event()));

    // then
    assertThat(thrown).isInstanceOf(EventDeliveryException.class).hasCause(cause);
  }

  @Test
  @DisplayName("EVENT-003, EVENT-007: sends the unchanged tenant key and complete envelope")
  void sendsEnvelopeWithTenantKey() {
    // given
    Event<String> event = event();
    when(kafkaTemplate.send(any(ProducerRecord.class)))
        .thenReturn(CompletableFuture.completedFuture(sendResult));

    // when
    uut.send("all-mails", event);

    // then
    ArgumentCaptor<ProducerRecord<String, Object>> record = ArgumentCaptor.captor();
    verify(kafkaTemplate).send(record.capture());
    assertThat(record.getValue().topic()).isEqualTo("all-mails");
    assertThat(record.getValue().key()).isEqualTo("jan@example.com");
    assertThat(record.getValue().value()).isEqualTo(event.value());
  }

  private static Event<String> event() {
    return Event.<String>builder()
        .key("jan@example.com")
        .value(new EventEnvelope<>("example.created", 1, "value"))
        .build();
  }
}
