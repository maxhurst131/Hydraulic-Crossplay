architectury {
    // Hydraulic has no @ExpectPlatform methods. The unused injected helper
    // embeds a project-specific identifier in otherwise reproducible JARs.
    injectInjectables = false
    common("neoforge", "fabric")
}

dependencies {
    // Optional server integrations. No mod classes are bundled into Hydraulic.
    compileOnly("maven.modrinth:waystones:ErVJRuWP") { isTransitive = false }
    compileOnly("maven.modrinth:shogi:9gkJoFhj") { isTransitive = false }
    compileOnly("maven.modrinth:balm:Y4W5Ikou") { isTransitive = false }
    compileOnly("maven.modrinth:ae2:xByGLM4z") { isTransitive = false }
    compileOnly("maven.modrinth:cc-tweaked:6Vr5Iwam") { isTransitive = false }
    testImplementation("org.geysermc.mcprotocollib:protocol:26.3-4") {
        exclude(group = "io.netty")
        exclude(group = "io.netty.incubator")
    }
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.12.2")
    compileOnly(libs.mixin)
    compileOnly(libs.mixinextras)
    testImplementation(libs.mixinextras)
    compileOnly(libs.geyser.api)
    testImplementation(libs.geyser.api)
    compileOnly(libs.geyser.core) {
        exclude(group = "io.netty")
        exclude(group = "io.netty.incubator")
    }

    api(libs.pack.converter)
    compileOnly(libs.examination.api)

    implementation(libs.auto.service)
    annotationProcessor(libs.auto.service)

    compileOnly(libs.bundles.configurate)
    testImplementation(libs.bundles.configurate)

    // Only here to suppress "unknown enum constant EnvType.CLIENT" warnings.
    compileOnly(libs.fabric.loader)
}

// Dependency-light checks; no Minecraft server or client is needed to run them.
val compatibilitySmokeTests = listOf(
    "checkBlockEntityCodec" to "org.geysermc.hydraulic.protocol.BlockEntityCodecTest",
    "checkPackCache" to "org.geysermc.hydraulic.pack.PackCacheSmokeTest",
    "checkItemIconModel" to "org.geysermc.hydraulic.item.ItemIconModelSmokeTest"
).map { (taskName, mainClassName) ->
    tasks.register<JavaExec>(taskName) {
        dependsOn(tasks.testClasses)
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass.set(mainClassName)
    }
}
tasks.check {
    dependsOn(compatibilitySmokeTests)
}
