package com.roy.android.reader.modules.settings

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.repo

class FontActivity : RowsActivity<FontViewModel>() {
  override val model = FontViewModel::class.java
  override val heading = R.string.reader_font
  private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, "font") }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION_CODES.UPSIDE_DOWN_CAKE <= Build.VERSION.SDK_INT) {
      val eink = repo.options.value.flag("eink")
      overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, if (eink) 0 else R.anim.font_hold, if (eink) 0 else R.anim.font_exit)
    }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      "import"             -> picker.launch(arrayOf("*/*"))
      "system", "imported" -> {
        if (!row.selected) {
          // Keep the imported file available when switching back to the default.
          repo.configure("font", if ("system" == row.key) "" else System.currentTimeMillis().toString())
        }
        finish()
      }
    }
  }

  @Suppress("DEPRECATION")
  override fun finish() {
    super.finish()
    if (Build.VERSION_CODES.UPSIDE_DOWN_CAKE > Build.VERSION.SDK_INT) {
      val eink = repo.options.value.flag("eink")
      overridePendingTransition(if (eink) 0 else R.anim.font_hold, if (eink) 0 else R.anim.font_exit)
    }
  }

  companion object {
    fun open(host: AppCompatActivity) {
      val intent = Intent(host, FontActivity::class.java)
      if (host.repo.options.value.flag("eink")) {
        host.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
      } else {
        val options = ActivityOptions.makeCustomAnimation(host, R.anim.font_enter, R.anim.font_hold)
        host.startActivity(intent, options.toBundle())
      }
    }
  }
}
