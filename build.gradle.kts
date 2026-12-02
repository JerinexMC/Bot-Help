plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.14"
}

group = "com.jerinex.basebot"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
}
