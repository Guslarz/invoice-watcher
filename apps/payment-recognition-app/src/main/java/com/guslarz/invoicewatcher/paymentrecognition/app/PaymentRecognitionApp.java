package com.guslarz.invoicewatcher.paymentrecognition.app;

import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingStage;
import com.guslarz.invoicewatcher.eventprocessor.kafka.service.ProcessorKafkaLifecycle;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class PaymentRecognitionApp {

  static void main(String[] args) {
    SpringApplication.run(PaymentRecognitionApp.class, args);
  }

  @Bean
  HealthIndicator paymentRecognitionListener(
      ProcessorKafkaLifecycle lifecycle, @Qualifier("paymentRecognitionStage") ProcessingStage stage) {
    return () -> lifecycle.isStageListening(stage.name())
        ? Health.up().build() : Health.down().build();
  }
}
