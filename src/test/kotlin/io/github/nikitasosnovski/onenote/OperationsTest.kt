package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.operations.OperationStore
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.*

class OperationsTest {
    @TempDir lateinit var directory: Path

    @Test fun `completed request survives restart and returns original result`() {
        val path = directory.resolve("operations.db")
        OperationStore(path).use {
            assertNull(it.reserve("request-123", "hash"))
            it.complete("request-123", "original-page")
        }
        OperationStore(path).use {
            assertEquals("original-page", it.reserve("request-123", "hash"))
            assertFailsWith<IllegalArgumentException> { it.reserve("request-123", "different") }
        }
    }

    @Test fun `uncertain request is blocked instead of creating a duplicate`() {
        OperationStore(directory.resolve("operations.db")).use {
            assertNull(it.reserve("request-123", "hash"))
            assertFailsWith<IllegalStateException> { it.reserve("request-123", "hash") }
        }
    }
}
