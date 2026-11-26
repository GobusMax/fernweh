// Room 3 with KSP on every target, and the exported schemas kept in the module's schemas/ folder
// (committed; migration tests validate against them).

plugins {
    id("fernweh.kmp-library")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

val libs = the<VersionCatalogsExtension>().named("libs")

kotlin {
    // Room generates the actual of an expect object (the database constructor).
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspJvm", libs.findLibrary("room3-compiler").get())
    add("kspAndroid", libs.findLibrary("room3-compiler").get())
}
