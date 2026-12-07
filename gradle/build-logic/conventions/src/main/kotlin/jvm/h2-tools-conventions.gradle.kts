package jvm

plugins { java }

val mainSources = the<JavaPluginExtension>().sourceSets.named("main")
val localH2Port = providers.gradleProperty("localH2Port").orElse("9093")
val localH2DataDir = providers.gradleProperty("localH2DataDir").orElse(
    layout.buildDirectory.dir("local-h2").map { it.asFile.absolutePath })
tasks.register<JavaExec>("localH2Server") {
  group = "application"
  description = "Starts a loopback H2 TCP server for shared disposable local data."
  classpath = mainSources.get().runtimeClasspath
  mainClass.set("org.h2.tools.Server")
  systemProperty("h2.bindAddress", "127.0.0.1")
  args("-tcp", "-tcpPort", localH2Port.get(), "-ifNotExists", "-baseDir", localH2DataDir.get())
}
tasks.register<JavaExec>("localH2Initialize") {
  group = "application"
  description = "Initializes an empty disposable local H2 database; refuses existing tables."
  classpath = mainSources.get().runtimeClasspath
  mainClass.set("com.guslarz.invoicewatcher.dao.userconfiguration.jpa.LocalH2SchemaInitializer")
  args("jdbc:h2:tcp://127.0.0.1:${localH2Port.get()}/./invoice-watcher")
}
