package com.guslarz.invoicewatcher.testing.testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SharedTestcontainersTest {
  @Test
  void createsIndependentUnstartedFixturesWithPinnedImages() {
    // given
    var firstKafka = SharedTestcontainers.kafka();
    var firstDatastore = SharedTestcontainers.datastore();
    // when
    var secondKafka = SharedTestcontainers.kafka();
    var secondDatastore = SharedTestcontainers.datastore();
    // then
    assertThat(firstKafka).isNotSameAs(secondKafka);
    assertThat(firstDatastore).isNotSameAs(secondDatastore);
    assertThat(firstKafka.getContainerId()).isNull();
    assertThat(secondKafka.getContainerId()).isNull();
    assertThat(firstDatastore.getContainerId()).isNull();
    assertThat(secondDatastore.getContainerId()).isNull();
    assertThat(SharedTestcontainers.image("kafka"))
        .startsWith("apache/kafka:")
        .doesNotEndWith(":latest");
    assertThat(SharedTestcontainers.image("datastore"))
        .startsWith("gcr.io/google.com/cloudsdktool/google-cloud-cli:")
        .doesNotEndWith(":latest");
  }
}
