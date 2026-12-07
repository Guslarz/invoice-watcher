plugins {
  id("springboot.app-conventions")
}

description = "Spring Boot application that recognizes Alert24 payment evidence."

dependencies {
  implementation(projects.libs.paymentRecognitionImpl)
  implementation(projects.libs.eventProcessorImpl)
  implementation(projects.libs.eventProcessorKafkaImpl)
  implementation(projects.libs.daoEventProcessingJpaImpl)
  implementation(projects.libs.daoEventProcessingFirestoreImpl)
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.web)
  testImplementation(testFixtures(projects.libs.testingTestcontainers))
  testImplementation(libs.spring.kafka)
  testImplementation(libs.testcontainers.kafka)
  testImplementation(libs.testcontainers.junit.jupiter)
}
