rootProject.name = "nostrino"

plugins {
  id("com.gradle.develocity") version "4.6.1"
}

develocity {
  buildScan {
    termsOfUseUrl = "https://gradle.com/terms-of-service"
    termsOfUseAgree = "yes"
  }
}

include(":lib")
include(":lib-test")
include(":buzz")
