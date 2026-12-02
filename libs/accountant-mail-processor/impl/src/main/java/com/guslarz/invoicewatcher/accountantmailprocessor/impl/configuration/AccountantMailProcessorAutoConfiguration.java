package com.guslarz.invoicewatcher.accountantmailprocessor.impl.configuration;

import com.guslarz.invoicewatcher.accountantmailprocessor.impl.properties.AccountantMailProcessorProperties;
import com.guslarz.invoicewatcher.accountantmailprocessor.impl.service.AccountantMailHandler;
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
@EnableConfigurationProperties(AccountantMailProcessorProperties.class)
@Import(AccountantMailHandler.class)
public class AccountantMailProcessorAutoConfiguration {

  @Bean
  ProcessingStage accountantMailStage(
      AccountantMailProcessorProperties properties, AccountantMailHandler handler) {
    return ProcessingStage.builder()
        .name("accountant-mail")
        .processingVersion("v1")
        .inputTopic(properties.inputTopic())
        .resultTopic(properties.resultTopic())
        .quarantineTopic(properties.quarantineTopic())
        .replayTopic(properties.replayTopic())
        .inputs(Set.of(new EventContract("mail.ingested", 1)))
        .outputs(Set.of(AccountantMailHandler.OUTPUT_CONTRACT))
        .handler(handler)
        .build();
  }
}
