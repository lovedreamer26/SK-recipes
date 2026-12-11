package com.sk.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sk.app.data.PhotoStorage
import com.sk.app.ui.receipts.ReceiptImportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReceiptCaptureTest {
    private val app: SkApplication = ApplicationProvider.getApplicationContext()

    @Test fun originalSurvivesPreviewAndSaveWithoutReencoding() {
        val storage = PhotoStorage(app)
        val fixture = File.createTempFile("receipt_test_", ".png", storage.receiptCaptureDirectory())
        var staged: File? = null
        var saved: File? = null
        try {
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            fixture.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", fixture)
            staged = File(requireNotNull(storage.stageReceiptImage(uri)))
            saved = File(requireNotNull(storage.saveReceiptImage(Uri.fromFile(staged))))
            assertEquals("png", saved.extension)
            assertArrayEquals(fixture.readBytes(), saved.readBytes())
            assertEquals(storage.photoDirectory().canonicalFile, saved.canonicalFile.parentFile)
        } finally {
            fixture.delete()
            staged?.delete()
            saved?.delete()
        }
    }

    @Test fun emptyOrCorruptOriginalDoesNotCreatePermanentFile() {
        val storage = PhotoStorage(app)
        val fixture = File.createTempFile("receipt_empty_", ".jpg", storage.receiptCaptureDirectory())
        val photos = storage.photoDirectory().list()?.toSet().orEmpty()
        try {
            assertNull(storage.saveReceiptImage(Uri.fromFile(fixture)))
            fixture.writeText("not an image")
            assertNull(storage.saveReceiptImage(Uri.fromFile(fixture)))
            assertEquals(photos, storage.photoDirectory().list()?.toSet().orEmpty())
        } finally { fixture.delete() }
    }

    @Test fun invalidAnswerRemainsAvailableAfterStateRestoration() = runBlocking {
        val saved = SavedStateHandle()
        val invalid = "{incorrect response"
        val vm = ReceiptImportViewModel(app.container, saved)
        withContext(Dispatchers.Main) {
            vm.setText(invalid)
            vm.parse()
        }
        val errorState = withTimeout(3_000) { vm.state.first { it.error != null } }
        assertEquals(invalid, errorState.text)
        assertNull(errorState.plan)
        assertEquals(invalid, ReceiptImportViewModel(app.container, saved).state.value.text)
    }
}
