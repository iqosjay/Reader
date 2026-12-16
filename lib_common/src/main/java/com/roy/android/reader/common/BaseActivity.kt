package com.roy.android.reader.common

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.databinding.DataBindingUtil
import androidx.databinding.ViewDataBinding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

abstract class BaseActivity<VM : BaseViewModel, Binding : ViewDataBinding> : AppCompatActivity() {
  @get:LayoutRes
  protected abstract val layout: Int
  protected abstract val model: Class<VM>
  protected val viewModel by lazy { ViewModelProvider(this)[model] }
  protected lateinit var binding: Binding
    private set

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    binding = DataBindingUtil.setContentView(this, layout)
    binding.lifecycleOwner = this
    ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
      val edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
      view.setPadding(edges.left, edges.top, edges.right, edges.bottom)
      insets
    }
  }

  protected fun visible(block: suspend CoroutineScope.() -> Unit) {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED, block)
    }
  }

  override fun onDestroy() {
    binding.unbind()
    super.onDestroy()
  }
}
