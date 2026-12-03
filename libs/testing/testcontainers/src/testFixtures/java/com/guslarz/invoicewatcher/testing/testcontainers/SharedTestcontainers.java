package com.guslarz.invoicewatcher.testing.testcontainers;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import lombok.experimental.UtilityClass;
import org.testcontainers.gcloud.DatastoreEmulatorContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/** Fresh unstarted fixtures; each test owns its container lifecycle. */
@UtilityClass
public class SharedTestcontainers {
  // Properties is mutable and used here only for reads after loading.
  @SuppressWarnings("checkstyle:ConstantName")
  private static final Properties settings = load();

  public KafkaContainer kafka() {
    return new KafkaContainer(DockerImageName.parse(image("kafka")));
  }

  public DatastoreEmulatorContainer datastore() {
    return new DatastoreEmulatorContainer(DockerImageName.parse(image("datastore")))
        .withFlags(setting("datastore.flags"));
  }

  public String image(String kind) {
    return setting(kind + ".image");
  }

  private String setting(String key) {
    String value = settings.getProperty(key);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Missing shared test container setting");
    }
    return value;
  }

  private Properties load() {
    try (InputStream input =
        SharedTestcontainers.class.getResourceAsStream("/testcontainers-images.properties")) {
      if (input == null) {
        throw new IllegalStateException("Missing shared test container resource");
      }
      Properties properties = new Properties();
      properties.load(input);
      return properties;
    } catch (IOException exception) {
      throw new IllegalStateException("Cannot read shared test container resource");
    }
  }
}
