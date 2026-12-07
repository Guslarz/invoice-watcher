plugins {
  id("springboot.lib-conventions")
}

description = "Email event processor for Erste Alert24 payment evidence."

dependencies {
  api(projects.libs.paymentRecognitionApi)
  api(projects.libs.eventProcessorApi)
  implementation(libs.jsoup)
  implementation(libs.spring.boot.starter.validation)
}
