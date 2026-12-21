package com.roy.android.reader.modules.scanner

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.repo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScannerPresenterTest {
  @Test
  fun galleryAndPermissionStateFollowTheEntryAcrossViewRecreation() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val original = ScannerView()
      val restored = ScannerView()
      ScannerPresenter().use { presenter ->
        presenter.initialize(instrumentation.targetContext.repo, Bundle.EMPTY)
        presenter.attach(original)
        assertTrue(presenter.requestPermissionOnce())
        assertTrue(presenter.beginGallery())
        assertFalse(original.galleryAvailable)
        presenter.detach()

        presenter.showMessage(R.string.scanner_message_permission_denied)
        presenter.attach(restored)
        assertFalse(presenter.requestPermissionOnce())
        assertFalse(presenter.beginGallery())
        assertFalse(restored.galleryAvailable)
        assertEquals(R.string.scanner_message_permission_denied, restored.hint)

        presenter.gallery(null)
        assertTrue(restored.galleryAvailable)
        assertFalse(original.galleryAvailable)
        assertEquals(R.string.scanner_message_ready, original.hint)
      }
    }
  }

  private class ScannerView : ScannerContract.IView {
    var galleryAvailable = false
    var hint = 0

    override fun showHint(message: Int) {
      hint = message
    }

    override fun setGalleryEnabled(enabled: Boolean) {
      galleryAvailable = enabled
    }

    override fun showFeedback(message: Int) {
      error("Unexpected feedback")
    }

    override fun closeScanner() {
      error("Unexpected close")
    }
  }
}
