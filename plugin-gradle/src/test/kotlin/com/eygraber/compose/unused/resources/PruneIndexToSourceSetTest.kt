package com.eygraber.compose.unused.resources

import com.eygraber.compose.unused.resources.ResourceRecord.Kind
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test

@Suppress("UnnamedParameterUse")
class PruneIndexToSourceSetTest {
  @Test
  fun `drops records of files outside the source set and keeps the rest`() {
    val index = ResourceIndexFormat.serialize(
      listOf(
        ResourceRecord(Kind.Declared, ResourceKey("com.example", "string", "a"), "src/Res.kt"),
        ResourceRecord(Kind.Referenced, ResourceKey("com.example", "string", "a"), "src/Screen.kt"),
        ResourceRecord(Kind.Referenced, ResourceKey("com.example", "string", "b"), "src/Excluded.kt"),
      ),
    )

    val pruned = pruneIndexToSourceSet(index, sourcePaths = setOf("src/Res.kt", "src/Screen.kt"))

    ResourceIndexFormat.parseRecords(pruned).map { it.sourceFile }.shouldContainExactly(
      "src/Res.kt",
      "src/Screen.kt",
    )
  }

  @Test
  fun `leaves an unparseable index alone`() {
    pruneIndexToSourceSet("not an index", sourcePaths = emptySet()) shouldBe "not an index"
  }
}
