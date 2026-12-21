val modId = project.property("mod_id") as String

architectury {
    platformSetupLoomIde()
    fabric()
}

patchGeyserRuntimeArtifacts("fabric")

val common: Configuration = configurations.create("common")
val developmentFabric: Configuration = configurations.getByName("developmentFabric")
val includeTransitive: Configuration = configurations.getByName("includeTransitive")

configurations {
    compileClasspath.get().extendsFrom(configurations["common"])
    runtimeClasspath.get().extendsFrom(configurations["common"])
    developmentFabric.extendsFrom(configurations["common"])
}

tasks {
    named<Jar>("mergeShadowAndJarJar") {
        from (
            zipTree( shadowJar.map { it.outputs.files.singleFile } ).matching {
                exclude("fabric.mod.json")
                exclude("LICENSE")
            },
            zipTree( jar.map { it.outputs.files.singleFile } ).matching {
                include("META-INF/jars/**")
                include("fabric.mod.json")
                include("LICENSE")
            }
        )
        archiveBaseName.set("${modId}-fabric")
    }

    shadowJar {
        archiveClassifier.set("dev-shadow")
        // Geyser-Fabric relocates the Bedrock protocol. Match its descriptors in our shared
        // session mixins and block updates without bundling a second protocol library.
        relocate("org.cloudburstmc.protocol", "org.geysermc.geyser.shaded.org.cloudburstmc.protocol")
        relocate("org.spongepowered.configurate", "org.geysermc.hydraulic.shaded.org.spongepowered.configurate")
    }

    jar {
        archiveClassifier.set("dev")
    }
}

dependencies {
    implementation(libs.fabric.loader)
    api(libs.fabric.api)
    common(project(":shared")) { isTransitive = false }
    compileOnly(libs.geyser.api)
    compileOnly("maven.modrinth:re-avaritia:Rkl6MLaO") { isTransitive = false }

    shadow(project(path = ":shared", configuration = "transformProductionFabric")) {
        isTransitive = false
    }

    runtimeOnly(libs.pack.converter)
    runtimeOnly(libs.examination.api)
    runtimeOnly(libs.examination.string)
    includeTransitive(libs.pack.converter)

    localRuntime(libs.bundles.configurate)
    shadow(libs.bundles.configurate) { isTransitive = false }

    localRuntime(libs.geyser.fabric) {
        exclude(group = "io.netty")
        exclude(group = "io.netty.incubator")
        exclude(group = "org.incendo")
    }
    localRuntime(libs.geyser.core) {
        exclude(group = "io.netty")
        exclude(group = "io.netty.incubator")
    }

    localRuntime(project(":test"))
}

sourceSets {
    main {
        java.srcDir(rootProject.file("adapters/src/main/java"))
        resources {
            srcDirs(project(":shared").sourceSets["main"].resources.srcDirs)
        }
    }
}
