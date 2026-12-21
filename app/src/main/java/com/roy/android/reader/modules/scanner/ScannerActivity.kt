package com.roy.android.reader.modules.scanner

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.AttributeSet
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import com.roy.android.reader.common.util.ViewUtils.setNavigationClickAction
import com.roy.android.reader.theme.Palette
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ScannerActivity : BaseActivity<ScannerContract.IView, ScannerPresenter>(), ScannerContract.IView {
  private val content get() = contentView as ScannerContentView

  override fun createPresenter() = ScannerPresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(ScannerContentView(context))
  }

  private val permission by activityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (!granted) {
      presenter.showMessage(R.string.scanner_message_permission_denied)
    } else if (isResumed && !isFinishing && !isDestroyed) {
      startCamera()
    }
  }
  private val gallery by activityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    presenter.gallery(uri)
  }
  private var ownsSecureFlag = false
  private var feedback: Snackbar? = null
  private lateinit var analysisExecutor: java.util.concurrent.ExecutorService
  private var imageAnalysis: ImageAnalysis? = null
  private var cameraRequested = false
  private var cameraPreview: Preview? = null
  private var cameraProvider: ProcessCameraProvider? = null
  private var torchCamera: Camera? = null
  private var torchSwitching = false

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    analysisExecutor = Executors.newSingleThreadExecutor()
    content.let { views ->
      views.scannerToolbar.let { toolbar ->
        toolbar.setNavigationClickAction { finish() }
        toolbar.setMenuClickAction { item ->
          if (R.id.scanner_menu_gallery != item.itemId) {
            return@setMenuClickAction false
          }
          openGallery()
          true
        }
      }
      views.scannerGuide.torchButton.setClickAction { toggleTorch() }
      views.scannerPreview.previewStreamState.observe(viewLifecycleOwner) { state ->
        views.scannerGuide.setStreaming(PreviewView.StreamState.STREAMING == state)
      }
    }
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        presenter.scanWhileResumed()
      }
    }
  }

  override fun closeScanner() {
    finish()
  }

  override fun showHint(@StringRes message: Int) {
    content.scannerGuide.hintText.setText(message)
  }

  override fun setGalleryEnabled(enabled: Boolean) {
    content.scannerToolbar.menu.findItem(R.id.scanner_menu_gallery).isEnabled = enabled
  }

  override fun showFeedback(@StringRes message: Int) {
    feedback?.dismiss()
    feedback = Snackbar.make(content, message, Snackbar.LENGTH_SHORT).also { it.show() }
  }

  private fun openGallery() {
    if (!presenter.beginGallery()) {
      return
    }
    try {
      gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    } catch (x: Throwable) {
      presenter.gallery(null)
      if (x !is ActivityNotFoundException) {
        throw x
      }
      showFeedback(R.string.scanner_gallery_open_error)
    }
  }

  override fun onPalette(colors: Palette) {
    content.let { views ->
      views.scannerToolbarContainer.setBackgroundColor(colors.brand)
      views.scannerGuide.setPrimary(colors.brand)
      views.scannerToolbar.let { bar ->
        bar.setTitleTextColor(colors.onBrand)
        bar.setNavigationIconTint(colors.onBrand)
        bar.menu.findItem(R.id.scanner_menu_gallery).icon?.mutate()?.setTint(colors.onBrand)
      }
    }
  }

  override fun onStart() {
    super.onStart()
    if (0 == (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)) {
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
      ownsSecureFlag = true
    }
  }

  override fun onResume() {
    super.onResume()
    if (!presenter.transferRunning) {
      finish()
      return
    }
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
      presenter.showMessage(R.string.scanner_message_camera_unavailable)
    } else if (PackageManager.PERMISSION_GRANTED == ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)) {
      startCamera()
    } else if (presenter.requestPermissionOnce()) {
      permission.launch(Manifest.permission.CAMERA)
    } else {
      presenter.showMessage(R.string.scanner_message_permission_denied)
    }
  }

  override fun onPause() {
    // The snackbar mounts on the host window, which outlives this page.
    feedback?.dismiss()
    feedback = null
    torchCamera?.let { camera ->
      if (torchSwitching || TorchState.ON == camera.cameraInfo.torchState.value) {
        camera.cameraControl.enableTorch(false)
      }
    }
    super.onPause()
  }

  override fun onStop() {
    // Popping the scanner hands the still-running transfer back to the previous page.
    if (!host.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !host.isChangingConfigurations) {
      presenter.onBackground()
    }
    if (ownsSecureFlag) {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
      ownsSecureFlag = false
    }
    super.onStop()
  }

  override fun onViewDestroyed() {
    try {
      imageAnalysis?.clearAnalyzer()
      val cases = listOfNotNull(cameraPreview, imageAnalysis)
      if (cases.isNotEmpty()) {
        cameraProvider?.unbind(*cases.toTypedArray())
      }
    } finally {
      cameraProvider = null
      cameraPreview = null
      imageAnalysis = null
      torchCamera = null
      torchSwitching = false
      analysisExecutor.shutdown()
      super.onViewDestroyed()
    }
  }

  private fun startCamera() {
    if (cameraRequested) {
      return
    }
    cameraRequested = true
    presenter.showMessage(R.string.scanner_message_ready)
    viewLifecycleOwner.lifecycleScope.launch {
      try {
        val provider = ProcessCameraProvider.awaitInstance(context.applicationContext)
        if (!isResumed || isFinishing || isDestroyed) {
          cameraRequested = false
          return@launch
        }
        val backCamera = CameraSelector.DEFAULT_BACK_CAMERA
        val frontCamera = CameraSelector.DEFAULT_FRONT_CAMERA
        val selector = when {
          provider.hasCamera(backCamera)  -> backCamera
          provider.hasCamera(frontCamera) -> frontCamera
          else                            -> {
            presenter.showMessage(R.string.scanner_message_camera_unavailable)
            return@launch
          }
        }

        val preview = Preview.Builder().build().also {
          it.setSurfaceProvider(content.scannerPreview.surfaceProvider)
        }
        val analysis = ImageAnalysis.Builder()
          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
          .build()
          .also {
            it.setAnalyzer(analysisExecutor, QRAnalyzer(presenter::onQRDecoded))
          }
        imageAnalysis = analysis
        cameraProvider = provider
        cameraPreview = preview
        observeCamera(provider.bindToLifecycle(viewLifecycleOwner, selector, preview, analysis))
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        imageAnalysis?.clearAnalyzer()
        presenter.showMessage(R.string.scanner_message_camera_unavailable)
      }
    }
  }

  private fun observeCamera(camera: Camera) {
    camera.cameraInfo.let { info ->
      if (info.hasFlashUnit()) {
        torchCamera = camera
        info.torchState.observe(viewLifecycleOwner) { updateTorchAction() }
        updateTorchAction()
      }
      info.cameraState.observe(viewLifecycleOwner) { state ->
        updateTorchAction()
        presenter.cameraStateChanged(null != state.error)
      }
    }
  }

  private fun updateTorchAction() {
    val info = torchCamera?.cameraInfo ?: return
    val torchOn = TorchState.ON == info.torchState.value
    val title = if (torchOn) {
      R.string.scanner_torch_off
    } else {
      R.string.scanner_torch_on
    }
    content.scannerGuide.torchButton.let {
      it.isVisible = true
      it.isEnabled = !torchSwitching && CameraState.Type.OPEN == info.cameraState.value?.type
      it.isSelected = torchOn
      it.contentDescription = getString(title)
    }
  }

  private fun toggleTorch() {
    val camera = torchCamera ?: return
    val info = camera.cameraInfo
    if (torchSwitching || CameraState.Type.OPEN != info.cameraState.value?.type) {
      return
    }
    val enable = TorchState.ON != info.torchState.value
    torchSwitching = true
    updateTorchAction()
    viewLifecycleOwner.lifecycleScope.launch {
      try {
        camera.cameraControl.enableTorch(enable).await()
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        if (!isDestroyed && !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
          showFeedback(R.string.scanner_torch_error)
        }
      } finally {
        torchSwitching = false
        if (!isDestroyed && !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
          updateTorchAction()
        }
      }
    }
  }

  private class ScannerContentView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val scannerToolbarContainer = FrameLayout(context).apply {
      this.id = R.id.scanner_toolbar_container
      this.elevation = 4.dpf
    }
    val scannerToolbar = MaterialToolbar(context).apply {
      this.id = R.id.scanner_toolbar
      setBackgroundColor(Color.TRANSPARENT)
      setNavigationIcon(R.drawable.ic_scanner_back)
      setNavigationContentDescription(R.string.scanner_back)
      setTitle(R.string.scanner_title)
      inflateMenu(R.menu.scanner_toolbar)
    }
    val scannerPreview = PreviewView(context).apply {
      this.id = R.id.scanner_preview
      this.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
      this.scaleType = PreviewView.ScaleType.FILL_CENTER
    }
    val scannerGuide = ScannerGuideView(context).apply {
      this.id = R.id.scanner_guide
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    init {
      orientation = VERTICAL
      val sizes = context.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.actionBarSize))
      val height = try {
        sizes.getDimensionPixelSize(0, 56.dpi)
      } finally {
        sizes.recycle()
      }
      scannerToolbarContainer.addView(scannerToolbar, MATCH_PARENT, height)
      addView(scannerToolbarContainer, MATCH_PARENT, WRAP_CONTENT)
      val preview = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        addView(scannerPreview, MATCH_PARENT, MATCH_PARENT)
        addView(scannerGuide, MATCH_PARENT, MATCH_PARENT)
      }
      addView(preview, LayoutParams(MATCH_PARENT, 0, 1f))
    }
  }
}
