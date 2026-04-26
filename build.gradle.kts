import net.ltgt.gradle.errorprone.errorprone

plugins {
  java
  // Shadow plugin — produces a fat JAR with runtime dependencies bundled.
  // Always active: bStats metrics are shaded into every plugin.
  // Also required when the plugin uses SQLite or other runtime libraries.
  // Uses gradleup fork (supports Java 21 bytecode via updated ASM).
  id("com.gradleup.shadow") version "9.4.1"

  // Error Prone — static analysis during compilation.
  // Catches common Java mistakes (bad @Override, threading issues, null handling)
  // as compile errors rather than runtime surprises.
  id("net.ltgt.errorprone") version "5.1.0"
}

group = "app.genesix.blocks" // Do not challenge

// ---------------------------------------------------------------------------
// Auto-incrementing patch version — bumps with each successful build.
// ---------------------------------------------------------------------------
// Reads the current patch number from version.txt (created automatically if
// missing). The version is MAJOR.MINOR.PATCH where MAJOR.MINOR is fixed and
// PATCH increments on every `gradle build`. This gives each coder cycle a
// unique version without manual intervention.
val versionFile = file("version.txt")
val patch = if (versionFile.exists()) {
    versionFile.readText().trim().toIntOrNull() ?: 0
} else 0
version = "1.0.$patch"

repositories {
  mavenCentral()
  maven {
    name = "papermc"
    url = uri("https://repo.papermc.io/repository/maven-public/")
  }

  // Vault API
  maven {
    name = "jitpack"
    url = uri("https://jitpack.io")
  }
}

dependencies {
  compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")

  // bStats — anonymous usage metrics for all genesix-generated plugins.
  // Shaded into the JAR via Shadow and relocated to avoid conflicts.
  implementation("org.bstats:bstats-bukkit:3.2.1")

  // If the plugin uses SQLite for data persistence, add the JDBC driver as a
  // runtime dependency so it gets shaded into the JAR:
  implementation("org.xerial:sqlite-jdbc:3.45.3.0")

  // Vault economy API — soft dependency; never shaded
  compileOnly("com.github.MilkBowl:VaultAPI:1.7") {
    exclude(group = "org.bukkit", module = "bukkit")
  }

  // Error Prone compiler — static analysis during javac
  errorprone("com.google.errorprone:error_prone_core:2.48.0")
}

java {
  toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

// Make javac error output cleaner for the AI agent — show all errors at once
// instead of stopping after a few, and suppress noisy warnings that aren't
// actionable (Error Prone handles the important warnings).
tasks.withType<JavaCompile>().configureEach {
  options.compilerArgs.addAll(listOf(
    "-Xmaxerrs", "50",     // Show up to 50 errors before stopping
    "-Xmaxwarns", "0",     // Suppress warnings (Error Prone handles these)
    "-Xlint:-deprecation", // Suppress deprecation notes — Paper API evolves; not actionable
  ))
  options.forkOptions.memoryMaximumSize = "256m"
  options.errorprone {
    // ── Promoted to ERROR ──────────────────────────────────────────
    error(
      "MissingOverride", "EqualsHashCode", "ReferenceEquality",
      "ThreadJoinLoop", "FutureReturnValueIgnored",
      "UnsynchronizedOverridesSynchronized", "NonAtomicVolatileUpdate",
      "LockNotBeforeTry", "SynchronizeOnNonFinalField",
      "WaitNotInLoop", "DoubleCheckedLocking",
      "MustBeClosedChecker", "StreamResourceLeak", "EmptyCatch",
      "FallThrough", "MissingCasesInEnumSwitch",
      "InfiniteRecursion", "Finally",
      "ReturnValueIgnored", "MutablePublicArray",
      "NarrowingCompoundAssignment", "DefaultCharset",
      "ModifyCollectionInEnhancedForLoop",
      "StringSplitter", "BareDotMetacharacter",
      "CatchAndPrintStackTrace", "BoxedPrimitiveConstructor",
      "StaticAssignmentInConstructor", "HidingField", "OperatorPrecedence",
      // Dead-computation: collection built but never read — usually a logic bug
      "ModifiedButNotUsed",
      // SimpleDateFormat is not thread-safe; static final sharing causes corruption
      "DateFormatConstant",
    )
    // ── Promoted to WARNING ────────────────────────────────────────
    warn("ClassCanBeStatic")
    // ── Disabled (conflict with Paper API patterns) ────────────────
    disable("UnusedVariable", "UnusedMethod", "JdkObsolete", "JavaUtilDate",
      // Always-true instanceof — misleading but harmless; Paper API patterns trigger it
      "BadInstanceof",
    )
  }
}

// ---------------------------------------------------------------------------
// Shadow plugin — always active for bStats relocation.
// ---------------------------------------------------------------------------
// Wires shadowJar into the build lifecycle so `gradle build` produces the
// fat JAR automatically. The shadowJar output replaces the standard jar.
//
// bStats must be relocated into the plugin's package to avoid conflicts
// with other plugins that also bundle bStats.
tasks.shadowJar {
  archiveClassifier.set("")
  relocate("org.bstats", "${project.group}.bstats")
}
tasks.jar {
  archiveClassifier.set("thin")
}
tasks.build {
  dependsOn(tasks.shadowJar)
}

// ---------------------------------------------------------------------------
// Expand version placeholder in plugin.yml — deterministic, runs every build.
// ---------------------------------------------------------------------------
// plugin.yml uses '${version}' which Gradle's resource filtering resolves
// from the project version (1.0.PATCH). This is the ONLY expanded property.
// name, main, api-version are handled by other mechanisms (coder rename,
// fixApiVersion task).
//
// We use a filter instead of expand() to avoid breaking other ${} patterns
// that might appear in resource files (e.g. MiniMessage placeholders).
tasks.named<Copy>("processResources") {
  filesMatching("plugin.yml") {
    expand("version" to version)
  }
}

// Print the output JAR path and size after a successful build.
tasks.named("build") {
  doLast {
    val jars = fileTree("build/libs").matching { include("*.jar"); exclude("*-thin.jar") }.files
    jars.forEach {
      val sizeMB = String.format("%.1f", it.length() / 1_048_576.0)
      println("BUILD_OUTPUT_JAR: ${it.absolutePath} (${sizeMB} MB)")
    }
  }
}


