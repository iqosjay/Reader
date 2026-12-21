package com.roy.android.reader.modules.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.centerInputText
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.theme.Palette
import com.google.android.material.R as MaterialR

class ThemeEditorActivity(id: String? = null) : BaseActivity<ThemeEditorContract.IView, ThemeEditorPresenter>(
  Bundle().apply { this.putString(EXTRA_THEME, id) }
), ThemeEditorContract.IView {
  private val content get() = contentView as EditorContentView
  private val image by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let(presenter::sample)
  }

  override fun createPresenter() = ThemeEditorPresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(EditorContentView(context))
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    presenter.restore(savedInstanceState)
    val title = if (null == args.getString(EXTRA_THEME)) { R.string.theme_new } else { R.string.theme_edit }
    useActionbar(content.barSlot, getString(title))
    content.let { views ->
      savedInstanceState?.getBundle(STATE_PICKER)?.let(views.picker::restoreEdit)
      views.primary.setClickAction { presenter.editAccent(false) }
      views.accent.setClickAction { presenter.editAccent(true) }
      views.automatic.setClickAction(1L) { presenter.automatic(views.automatic.isChecked) }
      views.picker.onColorChanged = presenter::change
      views.picker.onValidityChanged = { views.updateSave() }
      views.gallery.setClickAction { image.launch(arrayOf(MimeTypes.IMAGE)) }
      views.cover.setClickAction { presenter.sample(null) }
      views.nameField.doAfterTextChanged {
        presenter.rename(it.toString())
        views.updateSave()
      }
      views.save.setClickAction {
        if (isResumed && !isFinishing) {
          presenter.save()
          finish()
        }
      }
    }
  }

  override fun showName(name: String) {
    content.nameField.let {
      if (name != it.text.toString()) {
        it.setText(name)
      }
    }
  }

  override fun onPalette(colors: Palette) = content.paint(colors)

  override fun showDraft(colors: Palette, editingAccent: Boolean, automatic: Boolean, resetPicker: Boolean) {
    content.let { views ->
      views.preview.bind(colors)
      views.automatic.isChecked = automatic
      views.showColors(colors, editingAccent)
      views.picker.bindColor(if (editingAccent) { colors.accent } else { colors.primary }, force = resetPicker)
      views.updateSave()
    }
  }

  override fun showSampling(active: Boolean) = content.busy(active)

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    presenter.store(outState)
    outState.putBundle(STATE_PICKER, content.picker.saveEdit())
  }

  private class EditorContentView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val barSlot = FrameLayout(context)
    private val body = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER
      this.setPadding(16.dpi, 0, 16.dpi, 0)
    }
    val preview = ThemeBookshelfPreview(context).apply {
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
      this.contentDescription = context.getString(R.string.theme_preview)
    }
    private val form = LinearLayout(context).apply {
      this.orientation = VERTICAL
      this.setPadding(0, 8.dpi, 0, 16.dpi)
    }
    private val scroll = ScrollView(context).apply {
      this.id = R.id.theme_editor_scroll
      this.addView(form, MATCH_PARENT, WRAP_CONTENT)
    }
    private val progressSlot = FrameLayout(context)
    private val meter = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
      this.isIndeterminate = true
    }
    val picker = ThemeColorPicker(context).apply { this.id = R.id.theme_color_picker }
    val primary = button(R.string.theme_primary, MaterialR.attr.materialButtonOutlinedStyle)
    val accent = button(R.string.theme_accent, MaterialR.attr.materialButtonOutlinedStyle)
    val automatic = CheckBox(context).apply {
      this.textSize = 14f
      this.minHeight = 48.dpi
      this.setText(R.string.theme_auto)
    }
    val gallery = button(R.string.theme_gallery)
    val cover = button(R.string.theme_cover)
    private val nameBox = TextInputLayout(context, null, MaterialR.attr.textInputOutlinedDenseStyle).apply {
      this.hint = context.getString(R.string.theme_name)
    }
    val nameField = TextInputEditText(nameBox.context).apply {
      this.textSize = 16f
      this.setSingleLine()
      this.minHeight = 48.dpi
      this.filters = arrayOf(InputFilter.LengthFilter(64))
      this.setSelectAllOnFocus(true)
      this.centerInputText()
    }
    val save = button(R.string.theme_save, MaterialR.attr.materialButtonStyle)
    private val primaryDot = dot()
    private val accentDot = dot()

    init {
      orientation = VERTICAL
      addView(barSlot, MATCH_PARENT, 56.dpi)
      progressSlot.addView(meter, MATCH_PARENT, MATCH_PARENT)
      addView(progressSlot, MATCH_PARENT, 4.dpi)
      body.addView(preview, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
      body.addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
      addView(body, LayoutParams(MATCH_PARENT, 0, 1f))
      val fields = LinearLayout(context).apply {
        this.isBaselineAligned = false
        this.addView(primary, LayoutParams(0, MATCH_PARENT, 1f))
        this.addView(accent, LayoutParams(0, MATCH_PARENT, 1f))
      }
      primary.icon = primaryDot
      accent.icon = accentDot
      nameBox.addView(nameField, MATCH_PARENT, WRAP_CONTENT)
      form.run {
        addView(fields, MATCH_PARENT, WRAP_CONTENT)
        addView(automatic, MATCH_PARENT, WRAP_CONTENT)
        addView(picker, MATCH_PARENT, WRAP_CONTENT)
        addView(gallery, MATCH_PARENT, WRAP_CONTENT)
        addView(cover, MATCH_PARENT, WRAP_CONTENT)
        addView(nameBox, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
        addView(save, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
      }
      busy(true)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
      val availableWidth = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
      val availableHeight = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom - 60.dpi
      // Keep the preview visible alongside the sliders when a wide keyboard or landscape leaves little height.
      val wide = 600.dpi <= availableWidth && availableWidth > availableHeight
      body.orientation = if (wide) { HORIZONTAL } else { VERTICAL }
      (preview.layoutParams as LayoutParams).run {
        this.width = if (wide) { availableWidth * 2 / 5 } else { MATCH_PARENT }
        this.height = if (wide) { WRAP_CONTENT } else { (availableHeight / 3).coerceIn(0, 180.dpi) }
        marginEnd = if (wide) { 16.dpi } else { 0 }
      }
      scroll.layoutParams.run {
        this.width = if (wide) { 0 } else { MATCH_PARENT }
        this.height = if (wide) { MATCH_PARENT } else { 0 }
      }
      super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun button(label: Int, style: Int = androidx.appcompat.R.attr.borderlessButtonStyle) = MaterialButton(context, null, style).apply {
      this.setText(label)
      this.textSize = 14f
      this.minHeight = 48.dpi
      this.isAllCaps = false
      this.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
      this.iconTint = null
      this.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
      this.setPaddingRelative(8.dpi, 4.dpi, 8.dpi, 4.dpi)
    }

    private fun dot() = GradientDrawable().apply {
      this.shape = GradientDrawable.OVAL
      this.setSize(18.dpi, 18.dpi)
    }

    fun paint(colors: Palette) {
      body.setBackgroundColor(colors.background)
      progressSlot.setBackgroundColor(colors.background)
      meter.indeterminateTintList = ColorStateList.valueOf(colors.actionControl)
      nameField.setTextColor(colors.text)
      nameBox.let {
        it.isHintAnimationEnabled = !colors.eink
        it.defaultHintTextColor = ColorStateList.valueOf(colors.muted)
        it.hintTextColor = ColorStateList.valueOf(colors.actionText)
        it.boxStrokeColor = colors.actionControl
      }
      picker.paint(colors)
      automatic.let {
        it.setTextColor(colors.text)
        it.buttonTintList = ColorStateList(
          arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(colors.actionControl, colors.muted)
        )
      }
      for (button in listOf(primary, accent, gallery, cover)) {
        button.setTextColor(colors.actionText)
        button.strokeColor = ColorStateList.valueOf(colors.actionControl)
      }
      val border = ColorUtils.setAlphaComponent(colors.text, 84)
      primaryDot.setStroke(1.dpi, border)
      accentDot.setStroke(1.dpi, border)
      save.let {
        it.backgroundTintList = ColorStateList.valueOf(colors.action)
        it.setTextColor(colors.onAction)
      }
    }

    fun showColors(colors: Palette, editingAccent: Boolean) {
      primaryDot.setColor(colors.primary)
      accentDot.setColor(colors.accent)
      for (button in listOf(primary, accent)) {
        val selected = (button === accent) == editingAccent
        button.let {
          it.isSelected = selected
          it.strokeWidth = if (selected) { 2.dpi } else { 0 }
        }
      }
    }

    fun busy(active: Boolean) {
      meter.visibility = if (active) { VISIBLE } else { INVISIBLE }
      fun enable(view: View) {
        view.isEnabled = !active
        if (view is ViewGroup) {
          view.children.forEach { enable(it) }
        }
      }
      enable(form)
      updateSave()
    }

    fun updateSave() {
      val valid = picker.valid && !meter.isVisible && !nameField.text.isNullOrBlank()
      save.let {
        it.isEnabled = valid
        it.alpha = if (valid) { 1f } else { .4f }
      }
    }
  }

  companion object {
    const val EXTRA_THEME = "edit_theme_id"
    private const val STATE_PICKER = "draft_picker"
  }
}
