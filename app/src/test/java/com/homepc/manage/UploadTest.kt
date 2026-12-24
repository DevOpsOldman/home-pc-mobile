package com.homepc.manage

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException

class UploadTest {
    private val name = "资料 甲.bin"
    private val original = byteArrayOf(1, 2, 3)
    private val binary = ByteArray(170_123) { it.toByte() }
    private val source = UploadSource(name, binary.size.toLong()) { binary.inputStream() }

    private open class FakeDirectory(var target: ByteArray? = null) : UploadDirectory {
        var temp: ByteArrayOutputStream? = null
        var opens = 0
        override fun exists(name: String) = target != null
        override fun createTemp(name: String): OutputStream {
            assertTrue(name.endsWith(".part"))
            opens++
            return ByteArrayOutputStream().also { temp = it }
        }
        override fun publish(temp: String, name: String, overwrite: Boolean) {
            check(overwrite || target == null)
            target = this.temp!!.toByteArray()
        }
        override fun removeTemp(name: String) { temp = null }
    }

    @Test fun binaryAndUnknownSize() {
        val dir = FakeDirectory()
        assertEquals(UploadResult.Uploaded(binary.size.toLong()), dir.upload(source.copy(size = null), false) {})
        assertArrayEquals(binary, dir.target)
        assertNull(dir.temp)
    }

    @Test fun largeInputHasBoundedReadsAndWrites() {
        val length = 512L * 1024 * 1024 + 17
        var remaining = length
        var written = 0L
        val input = object : InputStream() {
            override fun read(): Int = error("expected bulk read")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                assertTrue(len <= 65536)
                assertEquals(length - remaining, written)
                if (remaining == 0L) return -1
                val n = minOf(len.toLong(), remaining).toInt()
                remaining -= n
                return n
            }
        }
        val dir = object : FakeDirectory() {
            override fun createTemp(name: String) = object : OutputStream() {
                override fun write(b: Int) = error("expected bulk write")
                override fun write(b: ByteArray, off: Int, len: Int) { written += len }
            }
            override fun publish(temp: String, name: String, overwrite: Boolean) = assertEquals(length, written)
        }
        assertEquals(UploadResult.Uploaded(length), dir.upload(UploadSource(name, length) { input }, false) {})
    }

    @Test fun cancelAtConflictNeverOpensEitherStream() {
        val dir = FakeDirectory(original)
        assertEquals(UploadResult.ConfirmOverwrite, dir.upload(source.copy(open = { error("opened") }), false) {})
        assertEquals(0, dir.opens)
        assertSame(original, dir.target)
    }

    @Test fun confirmedOverwriteAndTextRegression() {
        val dir = FakeDirectory(original)
        val text = UploadSource.text("测试.txt", "第一行\n第二行")
        assertEquals(UploadResult.ConfirmOverwrite, dir.upload(text, false) {})
        dir.upload(text, true) {}
        assertEquals("第一行\n第二行", dir.target!!.toString(Charsets.UTF_8))
        dir.upload(UploadSource.text(name, ""), true) {}
        assertEquals(0, dir.target!!.size)
    }

    @Test fun lateConflictRequiresConfirmation() {
        val dir = object : FakeDirectory() {
            override fun exists(name: String): Boolean {
                if (opens > 0) target = original
                return super.exists(name)
            }
        }
        assertEquals(UploadResult.ConfirmOverwrite, dir.upload(source, false) {})
        assertSame(original, dir.target)
        assertNull(dir.temp)
    }

    @Test fun permissionAndShortReadPreserveOriginal() {
        val dir = FakeDirectory(original)
        assertThrows(SecurityException::class.java) {
            dir.upload(source.copy(open = { throw SecurityException() }), true) {}
        }
        assertEquals(0, dir.opens)
        assertThrows(IllegalStateException::class.java) { dir.upload(source.copy(size = 999999L), true) {} }
        assertSame(original, dir.target)
        assertNull(dir.temp)
    }

    @Test fun readFailureClosesInputAndProtectsOriginal() {
        val dir = FakeDirectory(original)
        var closed = false
        val input = object : InputStream() {
            var count = 0
            override fun read(): Int = if (++count > 100) throw IOException() else 42
            override fun close() { closed = true }
        }
        assertThrows(IOException::class.java) { dir.upload(source.copy(open = { input }), true) {} }
        assertTrue(closed)
        assertSame(original, dir.target)
        assertNull(dir.temp)
    }

    @Test fun cancelledTransferAndFailedCommitPreserveOriginal() {
        val dir = object : FakeDirectory(original) {
            override fun publish(temp: String, name: String, overwrite: Boolean) { throw IOException() }
        }
        assertThrows(CancellationException::class.java) {
            dir.upload(source, true) { if ((dir.temp?.size() ?: 0) > 0) throw CancellationException() }
        }
        assertNull(dir.temp)
        assertThrows(IOException::class.java) { dir.upload(source, true) {} }
        assertSame(original, dir.target)
        assertNull(dir.temp)
    }

    @Test fun unsafeNamesRejectedBeforeWrite() {
        val dir = FakeDirectory()
        listOf("", ".", "..", "a/b", "a\\b", "*", "?.txt", "a\u0000", "\u202ex", "中".repeat(86)).forEach {
            assertThrows(IllegalArgumentException::class.java) { dir.upload(source.copy(name = it), false) {} }
        }
        assertEquals(0, dir.opens)
    }
}
