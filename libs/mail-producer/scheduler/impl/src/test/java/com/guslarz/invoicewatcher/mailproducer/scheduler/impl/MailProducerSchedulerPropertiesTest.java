package com.guslarz.invoicewatcher.mailproducer.scheduler.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.validation.FieldError;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class MailProducerSchedulerPropertiesTest {

  private final ApplicationContextRunner uut = new ApplicationContextRunner()
      .withUserConfiguration(PropertiesConfiguration.class);

  @Test
  @DisplayName("MAIL-001: fails to start with a rate below one second")
  void failsWithRateBelowOneSecond() {
    // given
    ApplicationContextRunner runner = uut
        .withPropertyValues("invoice-watcher.mail-producer.scheduler.rate=0s");

    // when
    runner.run(context -> {

      // then
      assertThat(context).hasFailed();
      assertThat(context.getStartupFailure()).rootCause()
          .isInstanceOfSatisfying(BindValidationException.class, failure -> {
            var errors = failure.getValidationErrors();
            assertThat(errors.getName().toString())
                .isEqualTo("invoice-watcher.mail-producer.scheduler");
            assertThat(errors.getAllErrors()).singleElement()
                .isInstanceOfSatisfying(FieldError.class, error ->
                    assertThat(error.getField()).isEqualTo("rate"));
          });
    });
  }

  @Test
  @DisplayName("MAIL-001: scans every hour by default")
  void defaultsToOneHour() {
    // given
    ApplicationContextRunner runner = uut;

    // when
    runner.run(context -> {

      // then
      assertThat(context).hasNotFailed();
      assertThat(context.getBean(MailProducerSchedulerProperties.class).rate())
          .isEqualTo(Duration.ofHours(1));
    });
  }

  @EnableConfigurationProperties(MailProducerSchedulerProperties.class)
  static class PropertiesConfiguration {
  }
}
