package com.eygraber.compose.unused.resources

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Drops records of files that are no longer in the compilation's source set. The compiler plugin
 * cannot do this itself, because it only sees the files of the current round.
 */
// Not an action of the compile task, because Gradle adds the classloader of each action to the cache key.
@DisableCachingByDefault(because = "Filters one small file")
public abstract class PruneComposeResourceIndexTask : DefaultTask() {

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.NONE)
  public abstract val compiledIndex: RegularFileProperty

  @get:Input
  @get:Optional
  public abstract val sourcePaths: SetProperty<String>

  @get:OutputFile
  public abstract val prunedIndex: RegularFileProperty

  @TaskAction
  public fun execute() {
    val compiled = compiledIndex.get().asFile
    val pruned = prunedIndex.get().asFile
    if(!compiled.isFile) {
      pruned.delete()
      return
    }

    val index = compiled.readText()
    pruned.writeText(sourcePaths.orNull?.let { paths -> pruneIndexToSourceSet(index, paths) } ?: index)
  }
}

internal fun pruneIndexToSourceSet(index: String, sourcePaths: Set<String>): String {
  val records = try {
    ResourceIndexFormat.parseRecords(index)
  }
  catch(_: IllegalArgumentException) {
    return index
  }
  catch(_: IllegalStateException) {
    return index
  }

  return ResourceIndexFormat.serialize(records.filter { it.sourceFile in sourcePaths })
}
