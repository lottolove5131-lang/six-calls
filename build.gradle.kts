plugins {
    kotlin("multiplatform") version "2.5.0"
}

repositories {
    mavenCentral()
}

kotlin {
    jvm()
    js {
        browser {
            commonWebpackConfig { outputFileName = "six-calls.js" }
            testTask { enabled = false }
        }
        nodejs {
            testTask { useMocha { timeout = "20s" } }
        }
        binaries.executable()
    }
    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.register<JavaExec>("balanceReport") {
    group = "verification"
    description = "Plays thousands of generated matches with simple strategies and prints how each one scores."
    val main = kotlin.jvm().compilations["main"]
    classpath = main.output.allOutputs + (main.runtimeDependencyFiles ?: files())
    mainClass = "sixcalls.BalanceReportKt"
}
