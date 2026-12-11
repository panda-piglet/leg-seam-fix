plugins {
    id("net.fabricmc.fabric-loom") version "1.20.1"
    `maven-publish`
}

version = project.property("mod_version") as String
group = project.property("maven_group") as String

base {
    archivesName.set(project.property("archives_base_name") as String)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    withSourcesJar()
}

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository {
            maven {
                name = "Modrinth"
                url = uri("https://api.modrinth.com/maven")
            }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
}

val skinLayers3dCompatClasspath = configurations.create("skinLayers3dCompatClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    minecraft("com.mojang:minecraft:${project.property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${project.property("loader_version")}")

    // Pinned compile-only optional compatibility target (never included/bundled in mod JAR or default runtime)
    val skinLayers3dDep = "maven.modrinth:3dskinlayers:${project.property("skinlayers3d_modrinth_version")}"
    compileOnly(skinLayers3dDep)
    testCompileOnly(skinLayers3dDep)
    skinLayers3dCompatClasspath(skinLayers3dDep)

    testImplementation("net.fabricmc:fabric-loader-junit:${project.property("loader_version")}")
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft_version" to (project.property("minecraft_version") as String),
        "loader_version" to (project.property("loader_version") as String)
    )
    inputs.properties(props)

    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.jar {
    from("LICENSE") {
        rename { "${it}_${base.archivesName.get()}" }
    }
}

// Primary test suite: runs under real Fabric Loader + MC 26.4 WITHOUT Skin Layers 3D on the runtime classpath
// (authentically verifies State 1: Skin Layers 3D absent -> zero classloading error, core C1b+W1 intact)
tasks.test {
    exclude("**/SkinLayers3DCompatLifecycleTest*.class")
    useJUnitPlatform {
        excludeTags("skinlayers3d-compat")
    }
}

// Optional compat test suite: runs plain JUnit with the pinned Skin Layers 3D JAR available for live
// OffsetProvider / ModelPartInjector / ModBase.config / bytecode ABI probe tests (without Fabric mod bootstrap)
val compatTest = tasks.register<Test>("compatTest") {
    description = "Runs Skin Layers 3D compatibility unit, lifecycle, PoseStack, and ABI probe tests."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    include("**/SkinLayers3DCompatLifecycleTest.class")
    classpath = sourceSets.test.get().runtimeClasspath.filter { file ->
        !file.name.startsWith("fabric-loader-junit")
    } + skinLayers3dCompatClasspath
    useJUnitPlatform {
        includeTags("skinlayers3d-compat")
    }
}

tasks.check {
    dependsOn(compatTest)
}
