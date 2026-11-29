plugins {
  id("springboot.lib-conventions")
}

description = "Google OAuth token, revocation and client credential contracts."

dependencies {
  api(projects.libs.daoUserConfigurationApi)
}
