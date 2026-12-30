package com.eygraber.compose.unused.resources

import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.plugin.InternalSubpluginOption
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption
import org.jetbrains.kotlin.gradle.tasks.KotlinCompileTool

private const val COMPOSE_RESOURCE_INDEX_USAGE = "compose-resource-index"
internal const val COMPILER_EXTENSION_NAME = "unusedComposeResourcesCompiler"

public class ComposeUnusedResourcesGradlePlugin : KotlinCompilerPluginSupportPlugin {
  override fun apply(target: Project) {
    val extension = target.extensions.create(
      COMPILER_EXTENSION_NAME,
      UnusedComposeResourcesCompilerExtension::class.java,
    )
    extension.includeTestCompilations.convention(true)

    val usage = target.objects.named(Usage::class.java, COMPOSE_RESOURCE_INDEX_USAGE)
    target.configurations.consumable(COMPOSE_RESOURCE_INDEX_CONFIGURATION) {
      attributes.attribute(Usage.USAGE_ATTRIBUTE, usage)
    }
  }

  override fun getCompilerPluginId(): String = COMPILER_PLUGIN_ID

  override fun getPluginArtifact(): SubpluginArtifact {
    val manifestVersion = this::class.java.`package`.implementationVersion

    return SubpluginArtifact(
      groupId = "com.eygraber",
      artifactId = "compose-unused-resources-compiler-plugin",
      version = manifestVersion ?: "1.0.5",
    )
  }

  override fun isApplicable(kotlinCompilation: KotlinCompilation<*>): Boolean {
    if(kotlinCompilation.target.platformType == KotlinPlatformType.common) return false

    val extension = kotlinCompilation.target.project.extensions.getByType(
      UnusedComposeResourcesCompilerExtension::class.java,
    )
    if(kotlinCompilation.target.name in extension.excludedTargets.get()) return false

    val isTestCompilation = kotlinCompilation.associatedCompilations.isNotEmpty()
    return !isTestCompilation || extension.includeTestCompilations.get()
  }

  override fun applyToCompilation(
    kotlinCompilation: KotlinCompilation<*>,
  ): Provider<List<SubpluginOption>> = with(kotlinCompilation.target.project) {
    // The target name disambiguates same-named compilations across KMP targets (every target has a
    // "main"); it is empty in Kotlin/JVM projects, which only have one target.
    val targetName = kotlinCompilation.target.name.ifEmpty { "kotlin" }
    val compilationPath = "compose-unused-resources/$targetName/${kotlinCompilation.name}"
    val compiledIndexDir = layout.buildDirectory.dir("intermediates/$compilationPath")
    val compiledIndexFile = compiledIndexDir.map { dir -> dir.file("resources.index") }
    val rootDir = layout.projectDirectory.asFile

    kotlinCompilation.compileTaskProvider.configure {
      // The index is claimed as a compile output so that cache hits restore it.
      // The output is the directory, not the index file, because the Kotlin plugin restores each
      // compile output as a directory.
      outputs.dir(compiledIndexDir).withPropertyName("composeUnusedResourcesIndex")
    }

    val pruneTask = tasks.register<PruneComposeResourceIndexTask>(
      "prune${kotlinCompilation.compileKotlinTaskName.replaceFirstChar(Char::uppercase)}ResourceIndex",
    ) {
      dependsOn(kotlinCompilation.compileTaskProvider)
      compiledIndex.set(compiledIndexFile)
      sourcePaths.set(
        kotlinCompilation.compileTaskProvider.flatMap { compileTask ->
          (compileTask as? KotlinCompileTool)?.sources?.elements?.map { files ->
            files.map { it.asFile.relativeToOrSelf(rootDir).invariantSeparatorsPath }
          }
        },
      )
      prunedIndex.set(layout.buildDirectory.file("$compilationPath/resources.index"))
    }

    configurations.named(COMPOSE_RESOURCE_INDEX_CONFIGURATION) {
      outgoing.artifact(pruneTask.flatMap { task -> task.prunedIndex })
    }

    // Internal options stay out of the task's input hash. An absolute path there would make the
    // cache key machine-specific.
    compiledIndexFile.map { file ->
      listOf(
        InternalSubpluginOption(
          key = COMPILER_PLUGIN_OPTION_OUTPUT_FILE,
          value = file.asFile.absolutePath,
        ),
        InternalSubpluginOption(
          key = COMPILER_PLUGIN_OPTION_ROOT_DIR,
          value = rootDir.absolutePath,
        ),
      )
    }
  }
}
