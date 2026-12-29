package com.nexio.pixiv.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import coil.request.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderFileDecoderTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun letteringCanWriteInPlaceWithoutChangingTheOriginal() {
        val file = folder.newFile()
        val source = Bitmap.createBitmap(127, 193, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLUE)
        source.setPixel(0, 0, Color.TRANSPARENT)
        file.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, it)) }

        val options = Options(RuntimeEnvironment.getApplication())
        val original = checkNotNull(decodeReaderFile(file, options, mutable = false))
        assertFalse(original.isSampled)
        val plain = (original.drawable as BitmapDrawable).bitmap
        assertFalse(plain.isMutable)
        assertTrue(source.sameAs(plain))
        val overlay = checkNotNull(decodeReaderFile(file, options, mutable = true))
        val editable = (overlay.drawable as BitmapDrawable).bitmap
        assertTrue(editable.isMutable)
        assertTrue(plain.sameAs(editable))
        editable.setPixel(0, 0, Color.WHITE)
        assertEquals(Color.TRANSPARENT, plain.getPixel(0, 0))
    }

    @Test
    fun unreadableFileAllowsStreamFallback() {
        val file = folder.newFile()
        file.writeText("invalid image")
        assertNull(decodeReaderFile(file, Options(RuntimeEnvironment.getApplication()), mutable = false))
    }
}
