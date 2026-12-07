package com.guslarz.invoicewatcher.paymentrecognition.impl.configuration;

import com.guslarz.invoicewatcher.paymentrecognition.impl.properties.PaymentRecognitionProperties;
import com.guslarz.invoicewatcher.paymentrecognition.impl.service.Alert24Handler;
import com.guslarz.invoicewatcher.eventprocessor.api.model.EventContract;
import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingStage;
import java.util.Set;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@AutoConfiguration(beforeName = {
    "com.guslarz.invoicewatcher.eventprocessor.impl.configuration.ProcessorAutoConfiguration",
    "com.guslarz.invoicewatcher.eventprocessor.kafka.configuration.ProcessorKafkaAutoConfiguration",
    "com.guslarz.invoicewatcher.eventprocessor.kafka.configuration.ProcessorKafkaLifecycleAutoConfiguration"
})
@EnableConfigurationProperties(PaymentRecognitionProperties.class)
@Import(Alert24Handler.class)
public class PaymentRecognitionAutoConfiguration {

  @Bean
  ProcessingStage paymentRecognitionStage(
      PaymentRecognitionProperties properties, Alert24Handler handler) {
    return ProcessingStage.builder()
        .name("payment-recognition")
        .processingVersion("v1")
        .inputTopic(properties.inputTopic())
        .resultTopic(properties.resultTopic())
        .quarantineTopic(properties.quarantineTopic())
        .replayTopic(properties.replayTopic())
        .inputs(Set.of(new EventContract("mail.ingested", 1)))
        .outputs(Set.of(Alert24Handler.OUTPUT_CONTRACT))
        .handler(handler)
        .build();
  }
}
