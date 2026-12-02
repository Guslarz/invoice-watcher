package com.guslarz.invoicewatcher.accountantmailprocessor.app;

import com.guslarz.invoicewatcher.eventprocessor.api.model.ProcessingStage;
import com.guslarz.invoicewatcher.eventprocessor.kafka.service.ProcessorKafkaLifecycle;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AccountantMailProcessorApp {

  static void main(String[] args) {
    SpringApplication.run(AccountantMailProcessorApp.class, args);
  }

  @Bean
  HealthIndicator accountantMailListener(
      ProcessorKafkaLifecycle lifecycle, @Qualifier("accountantMailStage") ProcessingStage stage) {
    return () -> lifecycle.isStageListening(stage.name()) ? Health.up().build() : Health.down().build();
  }
}
