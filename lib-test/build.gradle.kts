import com.bmuschko.gradle.docker.tasks.container.DockerCreateContainer
import com.bmuschko.gradle.docker.tasks.container.DockerStartContainer
import com.bmuschko.gradle.docker.tasks.image.DockerBuildImage
import com.bmuschko.gradle.docker.tasks.image.Dockerfile
import java.net.ServerSocket

plugins {
  id("java")
  id("kotlin")
  `java-library`
  alias(libs.plugins.dokka)
  id("com.bmuschko.docker-remote-api") version "10.0.0"
}

kotlin {
  jvmToolchain(11)
}

dependencies {
  implementation(project(":lib"))
  implementation(libs.kotestProperty)

  // ByteStrings
  implementation(libs.okIo)

  // JSON
  implementation(libs.moshi)

  // Curves
  implementation(libs.acinqSecp256k1JniJvm)
  implementation(libs.acinqSecp256k1Jvm)

  // Basic test libraries:

  testImplementation(libs.kotestAssertions)
  testImplementation(libs.kotestJunitRunnerJvm)
  testImplementation(libs.kotestProperty)
  testImplementation(libs.turbine)
  testRuntimeOnly(libs.slf4jSimple)
  testRuntimeOnly(libs.junitEngine)
}

dokka {
  moduleName.set("Nostrino Nostr SDK Testing Lib")
  dokkaSourceSets.main {
    includes.from("module.md")

    sourceLink {
      localDirectory.set(file("src/main/kotlin"))
      remoteUrl("https://github.com/cashapp/nostrino/tree/master/lib-test/src/main/kotlin")
      remoteLineSuffix.set("#L")
    }
  }
}

val createDockerfile by tasks.creating(Dockerfile::class) {
  from("scsibug/nostr-rs-relay:0.10.0")
}

val buildImage by tasks.creating(DockerBuildImage::class) {
  dependsOn(createDockerfile)
  images.add("scsibug/nostr-rs-relay:0.10.0")
}

val createContainer by tasks.creating(DockerCreateContainer::class) {
  onlyIf { !relayIsRunning(7707) }
  dependsOn(buildImage)
  targetImageId(buildImage.imageId)
  containerName.set("nostr-relay")
  hostConfig.portBindings.set(listOf("7707:8080"))
  hostConfig.autoRemove.set(true)
}

val startContainer by tasks.creating(DockerStartContainer::class) {
  onlyIf { !relayIsRunning(7707) }
  dependsOn(createContainer)
  targetContainerId(createContainer.containerId)
}

val createAuthContainer by tasks.creating(DockerCreateContainer::class) {
  onlyIf { !relayIsRunning(7710) }
  dependsOn(buildImage)
  targetImageId(buildImage.imageId)
  containerName.set("nostr-relay-nip42")
  hostConfig.portBindings.set(listOf("7710:8080"))
  hostConfig.binds.put(file("nip42-relay.toml").absolutePath, "/usr/src/app/config.toml")
  hostConfig.autoRemove.set(true)
}

val startAuthContainer by tasks.creating(DockerStartContainer::class) {
  onlyIf { !relayIsRunning(7710) }
  dependsOn(createAuthContainer)
  targetContainerId(createAuthContainer.containerId)
}

tasks.withType<Test>().configureEach {
  dependsOn(startContainer, startAuthContainer)
}

fun relayIsRunning(port: Int) =
  try {
    val s = ServerSocket(port)
    s.close()
    false
  } catch (_: java.io.IOException) {
    true
  }

// Publishing

configure<JavaPluginExtension> {
  withSourcesJar()
  withJavadocJar()
}

mavenPublishing {
  val publishingExtension = extensions.getByType(PublishingExtension::class.java)

  pomFromGradleProperties()
  publishToMavenCentral(automaticRelease = true)
  signAllPublications()

  publishingExtension.publications.create<MavenPublication>("maven") {
    from(components["java"])
  }
}
