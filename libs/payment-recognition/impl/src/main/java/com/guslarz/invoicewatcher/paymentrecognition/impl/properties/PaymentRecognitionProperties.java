package com.guslarz.invoicewatcher.paymentrecognition.impl.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Kafka topics used by the payment-recognition processor.
 *
 * @param inputTopic Required. Topic containing ingested mail events.
 * @param resultTopic Required. Topic for recognized payment evidence and review results.
 * @param quarantineTopic Required. Topic for processing failures requiring operational recovery.
 * @param replayTopic Required. Topic for isolated authorized replay deliveries.
 */
@Validated
@ConfigurationProperties("invoice-watcher.payment-recognition")
public record PaymentRecognitionProperties(
    @NotBlank String inputTopic,
    @NotBlank String resultTopic,
    @NotBlank String quarantineTopic,
    @NotBlank String replayTopic) {}
