plugins {
    id("com.android.application")
}

val fixtureVersionCode = providers.gradleProperty("fixtureVersionCode").getOrElse("1").toInt()
val fixtureVersionName = providers.gradleProperty("fixtureVersionName").getOrElse("1.0")
val fixtureKeystore = providers.gradleProperty("fixtureKeystore").orNull
val fixtureKeystorePassword = providers.gradleProperty("fixtureKeystorePassword").orNull
val fixtureKeyAlias = providers.gradleProperty("fixtureKeyAlias").getOrElse("fixture")
val fixtureKeyPassword = providers.gradleProperty("fixtureKeyPassword").orNull

android {
    namespace = "com.agentshelf.fixture"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.agentshelf.fixture"
        minSdk = 26
        targetSdk = 36
        versionCode = fixtureVersionCode
        versionName = fixtureVersionName
    }

    signingConfigs {
        if (fixtureKeystore != null && fixtureKeystorePassword != null && fixtureKeyPassword != null) {
            create("fixture") {
                storeFile = file(fixtureKeystore)
                storePassword = fixtureKeystorePassword
                keyAlias = fixtureKeyAlias
                keyPassword = fixtureKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("fixture")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
