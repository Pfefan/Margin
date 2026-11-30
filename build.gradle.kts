import io.gitlab.arturbosch.detekt.Detekt

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt)
}

val ktlintConfiguration by configurations.creating {
    attributes {
        attribute(org.gradle.api.attributes.Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(org.gradle.api.attributes.Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
    }
}

dependencies {
    ktlintConfiguration(libs.ktlint.cli)
}

subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")

    detekt {
        buildUponDefaultConfig = true
        allRules = false
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    }

    tasks.withType<Detekt>().configureEach {
        jvmTarget = "17"
        reports {
            html.required.set(false)
            sarif.required.set(false)
            txt.required.set(false)
            xml.required.set(false)
        }
    }

    tasks.register("ktlintCheckSource", JavaExec::class) {
        group = "verification"
        description = "Checks Kotlin sources with ktlint."
        classpath = ktlintConfiguration
        mainClass.set("com.pinterest.ktlint.Main")
        args("src/**/*.kt")
        workingDir = projectDir
        isEnabled = project.layout.projectDirectory.dir("src").asFile.exists()
    }

    tasks.register("ktlintFormatSource", JavaExec::class) {
        group = "formatting"
        description = "Formats Kotlin sources with ktlint."
        classpath = ktlintConfiguration
        mainClass.set("com.pinterest.ktlint.Main")
        args("-F", "src/**/*.kt")
        workingDir = projectDir
        isEnabled = project.layout.projectDirectory.dir("src").asFile.exists()
    }
}

val ktlint by tasks.registering {
    group = "verification"
    description = "Aggregates per-project ktlint checks."
    val sourceProjects = subprojects.filter { it.layout.projectDirectory.dir("src").asFile.exists() }
    dependsOn(sourceProjects.map { "${it.path}:ktlintCheckSource" })
}

val ktlintFormat by tasks.registering {
    group = "formatting"
    description = "Aggregates per-project ktlint formatting."
    val sourceProjects = subprojects.filter { it.layout.projectDirectory.dir("src").asFile.exists() }
    dependsOn(sourceProjects.map { "${it.path}:ktlintFormatSource" })
}

val ci by tasks.registering {
    group = "verification"
    description = "Runs everything CI runs: build, tests, ktlint, detekt and lint."
    val sourceProjects = subprojects.filter { it.layout.projectDirectory.dir("src").asFile.exists() }
    val testedProjects = subprojects.filter { it.tasks.names.contains("test") }
    dependsOn(
        ":app:assembleDebug",
        ":app:lintDebug",
        ktlint,
        sourceProjects.map { "${it.path}:detekt" },
        testedProjects.map { "${it.path}:test" },
    )
}
