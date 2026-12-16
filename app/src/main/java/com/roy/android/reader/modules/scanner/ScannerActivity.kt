package com.roy.android.reader.modules.scanner

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.google.android.material.snackbar.Snackbar
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import com.roy.android.reader.common.util.ViewUtils.setNavigationClickAction
import com.roy.android.reader.modules.ReaderActivity
import com.roy.android.reader.databinding.ActivityScannerBinding
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.repo
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ScannerActivity : ReaderActivity<ScannerViewModel, ActivityScannerBinding>() {
  override val layout = R.layout.activity_scanner
  override val model = ScannerViewModel::class.java

  private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted && !isFinishing && !isDestroyed) {
      startCamera()
    } else {
      viewModel.showMessage(R.string.scanner_message_permission_denied)
    }
  }
  private val gallery = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    viewModel.gallery(applicationContext.contentResolver, uri)
  }
  private lateinit var analysisExecutor: java.util.concurrent.ExecutorService
  private var imageAnalysis: ImageAnalysis? = null
  private var cameraRequested = false
  private var cameraPreview: Preview? = null
  private var cameraProvider: ProcessCameraProvider? = null
  private var torchCamera: Camera? = null
  private var torchSwitching = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    analysisExecutor = Executors.newSingleThreadExecutor()
    cameraRequested = false
    binding.let { views ->
      views.vm = viewModel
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
      views.scannerTorch.setClickAction { toggleTorch() }
      views.scannerPreview.previewStreamState.observe(this) { state ->
        views.scannerGuide.setStreaming(PreviewView.StreamState.STREAMING == state)
      }
    }
    val owner = this
    owner.lifecycleScope.launch {
      owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        launch {
          viewModel.results.collect { codes ->
            if (codes.any(repo.transfer::approve)) {
              finish()
            } else {
              viewModel.showMessage(R.string.scanner_message_invalid_code)
            }
          }
        }
        launch {
          val galleryItem = binding.scannerToolbar.menu.findItem(R.id.scanner_menu_gallery)
          viewModel.galleryActive.collect { active -> galleryItem.isEnabled = !active }
        }
        launch {
          viewModel.feedback.collect { message ->
            Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
          }
        }
        launch {
          repo.transfer.status.collect { status ->
            if (status.isEmpty()) {
              finish()
            }
          }
        }
      }
    }
  }

  private fun openGallery() {
    if (!viewModel.galleryActive.compareAndSet(false, true)) {
      return
    }
    try {
      gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    } catch (x: Throwable) {
      viewModel.galleryActive.value = false
      if (x !is ActivityNotFoundException) {
        throw x
      }
      Snackbar.make(binding.root, R.string.scanner_gallery_open_error, Snackbar.LENGTH_SHORT).show()
    }
  }

  override fun onPalette(colors: Palette) {
    binding.let { views ->
      views.scannerToolbarContainer.setBackgroundColor(colors.brand)
      views.scannerGuide.setPrimary(colors.brand)
      views.scannerToolbar.let { bar ->
        bar.setTitleTextColor(colors.onBrand)
        bar.setNavigationIconTint(colors.onBrand)
        bar.menu.findItem(R.id.scanner_menu_gallery).icon?.mutate()?.setTint(colors.onBrand)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    if (repo.transfer.status.value.isEmpty()) {
      finish()
      return
    }
    viewModel.bindResources(repo.strings.resources)
    if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
      viewModel.showMessage(R.string.scanner_message_camera_unavailable)
    } else if (PackageManager.PERMISSION_GRANTED == ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)) {
      startCamera()
    } else if (!viewModel.asked) {
      viewModel.asked = true
      permission.launch(Manifest.permission.CAMERA)
    } else {
      viewModel.showMessage(R.string.scanner_message_permission_denied)
    }
  }

  override fun onPause() {
    torchCamera?.let { camera ->
      if (torchSwitching || TorchState.ON == camera.cameraInfo.torchState.value) {
        camera.cameraControl.enableTorch(false)
      }
    }
    super.onPause()
  }

  override fun onStop() {
    if (!isFinishing && !viewModel.galleryActive.value && !isChangingConfigurations) {
      repo.transfer.stop()
    }
    super.onStop()
  }

  override fun onDestroy() {
    imageAnalysis?.clearAnalyzer()
    val cases = listOfNotNull(cameraPreview, imageAnalysis)
    if (cases.isNotEmpty()) {
      cameraProvider?.unbind(*cases.toTypedArray())
    }
    cameraProvider = null
    cameraPreview = null
    imageAnalysis = null
    torchCamera = null
    torchSwitching = false
    analysisExecutor.shutdown()
    super.onDestroy()
  }

  private fun startCamera() {
    if (cameraRequested) {
      return
    }
    cameraRequested = true
    viewModel.showMessage(R.string.scanner_message_ready)
    lifecycleScope.launch {
      try {
        val provider = ProcessCameraProvider.awaitInstance(applicationContext)
        if (isFinishing || isDestroyed) {
          return@launch
        }
        val backCamera = CameraSelector.DEFAULT_BACK_CAMERA
        val frontCamera = CameraSelector.DEFAULT_FRONT_CAMERA
        val selector = when {
          provider.hasCamera(backCamera)  -> backCamera
          provider.hasCamera(frontCamera) -> frontCamera
          else                            -> {
            viewModel.showMessage(R.string.scanner_message_camera_unavailable)
            return@launch
          }
        }

        val preview = Preview.Builder().build().also {
          it.setSurfaceProvider(binding.scannerPreview.surfaceProvider)
        }
        val analysis = ImageAnalysis.Builder()
          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
          .build()
          .also {
            it.setAnalyzer(analysisExecutor, QRAnalyzer(viewModel::onQRDecoded))
          }
        imageAnalysis = analysis
        cameraProvider = provider
        cameraPreview = preview
        observeCamera(provider.bindToLifecycle(this@ScannerActivity, selector, preview, analysis))
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        imageAnalysis?.clearAnalyzer()
        viewModel.showMessage(R.string.scanner_message_camera_unavailable)
      }
    }
  }

  private fun observeCamera(camera: Camera) {
    camera.cameraInfo.let { info ->
      if (info.hasFlashUnit()) {
        torchCamera = camera
        info.torchState.observe(this) { updateTorchAction() }
        updateTorchAction()
      }
      info.cameraState.observe(this) { state ->
        updateTorchAction()
        if (null != state.error) {
          viewModel.showMessage(R.string.scanner_message_camera_unavailable)
        } else if (R.string.scanner_message_camera_unavailable == viewModel.messageId) {
          viewModel.showMessage(R.string.scanner_message_ready)
        }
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
    binding.scannerTorch.let {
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
    lifecycleScope.launch {
      try {
        camera.cameraControl.enableTorch(enable).await()
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        if (!isDestroyed && !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
          Snackbar.make(binding.root, R.string.scanner_torch_error, Snackbar.LENGTH_SHORT).show()
        }
      } finally {
        torchSwitching = false
        if (!isDestroyed && !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
          updateTorchAction()
        }
      }
    }
  }
}
