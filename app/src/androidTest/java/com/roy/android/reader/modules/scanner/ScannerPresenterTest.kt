package com.roy.android.reader.modules.scanner

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.modules.transfer.DirectInvitation
import com.roy.android.reader.modules.transfer.HotspotInfo
import com.roy.android.reader.repo
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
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

  @Test
  fun phoneModeAcceptsOnlyInvitationsAndReturnsOnceWhileResumed() = runBlocking(Dispatchers.Main) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val hotspot = HotspotInfo("Reader 📚", "room-1234", false, "192.168.1.2")
    val code = DirectInvitation(hotspot, 40321, 155L, "a".repeat(64), ByteArray(32) { 1 }).encode()
    val view = ScannerView()
    ScannerPresenter().use { presenter ->
      presenter.initialize(context.repo, ScannerActivity(direct = true).args)
      presenter.attach(view)
      assertTrue(presenter.canScan)
      assertEquals(R.string.direct_scan_hint, view.hint)
      presenter.cameraStateChanged(true)
      presenter.cameraStateChanged(false)
      assertEquals(R.string.direct_scan_hint, view.hint)

      presenter.onQRDecoded(code)
      val scanning = launch(start = CoroutineStart.UNDISPATCHED) { presenter.scanWhileResumed() }
      presenter.onQRDecoded("reader://transfer/" + "b".repeat(64))
      yield()
      assertEquals(R.string.direct_invalid_code, view.hint)
      assertTrue(view.results.isEmpty())

      presenter.onQRDecoded(code)
      presenter.onQRDecoded(code)
      withTimeout(2.seconds) {
        scanning.join()
        presenter.scanWhileResumed()
      }
      assertEquals(listOf(code), view.results)
    }
  }

  private class ScannerView : ScannerContract.IView {
    var galleryAvailable = false
    var hint = 0
    val results = mutableListOf<String?>()

    override fun showHint(message: Int) {
      hint = message
    }

    override fun setGalleryEnabled(enabled: Boolean) {
      galleryAvailable = enabled
    }

    override fun showFeedback(message: Int) {
      error("Unexpected feedback")
    }

    override fun closeScanner(invitation: String?) {
      results.add(invitation)
    }
  }
}
