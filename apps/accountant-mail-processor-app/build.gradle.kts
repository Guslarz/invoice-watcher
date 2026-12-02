plugins {
  id("springboot.app-conventions")
}

description = "Spring Boot application that recognizes monthly obligations in accountant mail."

dependencies {
  implementation(projects.libs.accountantMailProcessorImpl)
  implementation(projects.libs.eventProcessorImpl)
  implementation(projects.libs.eventProcessorKafkaImpl)
  implementation(projects.libs.daoUserConfigurationJpaImpl)
  implementation(projects.libs.daoUserConfigurationFirestoreImpl)
  implementation(projects.libs.daoEventProcessingJpaImpl)
  implementation(projects.libs.daoEventProcessingFirestoreImpl)
  implementation(projects.libs.secretAes)
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.web)
  testImplementation(testFixtures(projects.libs.testingTestcontainers))
  testImplementation(libs.angus.mail)
  testImplementation(libs.spring.kafka)
  testImplementation(libs.testcontainers.kafka)
  testImplementation(libs.testcontainers.junit.jupiter)
}
