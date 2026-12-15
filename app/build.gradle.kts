plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace="org.bibleai"; compileSdk=35; defaultConfig { applicationId="org.bibleai"; minSdk=26; targetSdk=35; versionCode=13; versionName="0.13" }; buildFeatures { compose=true }; compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies { implementation(platform("androidx.compose:compose-bom:2024.12.01")); implementation("androidx.activity:activity-compose:1.9.3"); implementation("androidx.compose.material3:material3") }
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.google.ai.edge.litertlm:litertlm-android:latest.release")
}

val scriptureAssets = layout.buildDirectory.dir("generated/scriptureAssets")
val prepareScripture by tasks.registering(Exec::class) {
    inputs.files(rootProject.file("scripts/import_scripture.py"), rootProject.file("scripture/editions.json"))
    outputs.dir(scriptureAssets)
    commandLine("python3", rootProject.file("scripts/import_scripture.py"),
        "--cache", rootProject.layout.buildDirectory.dir("scripture-cache").get().asFile,
        "--output", scriptureAssets.get().dir("scripture").asFile)
}
android.sourceSets["main"].assets.srcDir(scriptureAssets)
tasks.named("preBuild").configure { dependsOn(prepareScripture) }

val bundledFonts = layout.buildDirectory.dir("generated/bundledFonts")
val prepareFonts by tasks.registering(Exec::class) {
    inputs.files(rootProject.file("scripts/import_fonts.py"), rootProject.file("scripture/fonts.json"))
    outputs.dir(bundledFonts)
    commandLine("python3", rootProject.file("scripts/import_fonts.py"), "--output", bundledFonts.get().asFile)
}
android.sourceSets["main"].res.srcDir(bundledFonts.map { it.dir("res") })
android.sourceSets["main"].assets.srcDir(bundledFonts.map { it.dir("assets") })
tasks.named("preBuild").configure { dependsOn(prepareFonts) }
