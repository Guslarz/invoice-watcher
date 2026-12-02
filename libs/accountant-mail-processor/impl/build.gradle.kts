plugins {
  id("springboot.lib-conventions")
}

description = "Email event processor for monthly accountant statements."

dependencies {
  api(projects.libs.accountantMailProcessorApi)
  implementation(projects.libs.daoUserConfigurationApi)
  implementation(projects.libs.daoEventProcessingApi)
  implementation(projects.libs.eventProcessorApi)
  implementation(libs.angus.mail)
  implementation(libs.jsoup)
  implementation(libs.spring.boot.starter.validation)
}
