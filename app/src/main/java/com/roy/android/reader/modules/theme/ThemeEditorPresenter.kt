package com.roy.android.reader.modules.theme

import android.net.Uri
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

interface ThemeEditorContract {
  interface IView : IBaseView {
    fun showName(name: String)
    fun showDraft(colors: Palette, editingAccent: Boolean, automatic: Boolean, resetPicker: Boolean)
    fun showSampling(active: Boolean)
  }
}

class ThemeEditorPresenter : BasePresenter<ThemeEditorContract.IView>() {
  private var draft: ThemeChoice? = null
  private var editingAccent = false
  private var sampling: Job? = null
  private var pendingReset = false

  override fun onAttach(iv: ThemeEditorContract.IView) {
    observe {
      repo.ready.first { it }
      initializeDraft()
      iv.showName(requireNotNull(draft).name)
      render(resetPicker = false)
      iv.showSampling(sampling?.isActive ?: false)
    }
  }

  private fun initializeDraft() {
    if (null != draft) {
      return
    }
    val options = repo.options.value
    val saved = options.savedThemes()
    val id = args.getString(ThemeEditorActivity.EXTRA_THEME)
    saved.firstOrNull { id == it.id }?.let {
      draft = it
      return
    }
    val colors = options.palette(repo.strings)
    val accent = colors.accent.takeIf { options.values.containsKey(PreferenceKeys.THEME_ACCENT) }
    val used = saved.mapTo(hashSetOf()) { it.name }
    val name = generateSequence(1) { it + 1 }.map { repo.strings.getString(R.string.theme_number, it) }.first { it !in used }
    draft = ThemeChoice(name, colors.primary, accent, UUID.randomUUID().toString())
  }

  fun restore(state: Bundle?) {
    if (null != draft || null == state) {
      return
    }
    val id = state.getString(STATE_ID) ?: return
    val name = state.getString(STATE_NAME) ?: return
    val accent = if (state.containsKey(STATE_ACCENT)) { state.getInt(STATE_ACCENT) } else { null }
    draft = ThemeChoice(name, state.getInt(STATE_PRIMARY), accent, id)
    editingAccent = state.getBoolean(STATE_EDITING_ACCENT)
  }

  fun store(state: Bundle) {
    val choice = draft ?: return
    state.run {
      putString(STATE_ID, choice.id)
      putString(STATE_NAME, choice.name)
      putInt(STATE_PRIMARY, choice.primary)
      choice.accent?.let { putInt(STATE_ACCENT, it) }
      putBoolean(STATE_EDITING_ACCENT, editingAccent)
    }
  }

  private fun render(resetPicker: Boolean = true) {
    val choice = draft ?: return
    // Sampling can complete between the old view detaching and the new view restoring its input.
    pendingReset = pendingReset || resetPicker
    val view = iv ?: return
    val colors = repo.options.value.palette(repo.strings, choice.primary, choice.accent)
    view.showDraft(colors, editingAccent, null == choice.accent, pendingReset)
    pendingReset = false
  }

  fun editAccent(accent: Boolean) {
    if (editingAccent != accent) {
      editingAccent = accent
      render()
    }
  }

  fun automatic(enabled: Boolean) {
    val choice = draft ?: return
    if (enabled == (null == choice.accent)) {
      return
    }
    val accent = if (enabled) { null } else { Palette.accent(repo.app, choice.primary) }
    draft = choice.copy(accent = accent)
    render(resetPicker = editingAccent)
  }

  fun change(color: Int) {
    val choice = draft ?: return
    draft = if (editingAccent) { choice.copy(accent = color) } else { choice.copy(primary = color) }
    // Preserve the text cursor and precise HSV channels during a drag.
    render(resetPicker = false)
  }

  fun sample(uri: Uri?) {
    sampling?.cancel()
    sampling = scope.launch {
      iv?.showSampling(true)
      repo.ready.first { it }
      initializeDraft()
      val result = if (null == uri) {
        ThemeImageColors.fromRecentBook(repo)
      } else {
        ThemeImageColors.fromImage(repo.app, uri)
      }
      if (null == result) {
        val message = if (null == uri) { R.string.theme_no_cover } else { R.string.unsupported_image }
        repo.notice(repo.strings.getString(message))
      } else {
        draft = draft?.copy(primary = result.first, accent = result.second)
        editingAccent = false
        render()
      }
      iv?.showSampling(false)
    }
  }

  fun rename(name: String) {
    draft = draft?.copy(name = name)
  }

  fun save() {
    val choice = draft ?: return
    val saved = choice.copy(name = choice.name.trim())
    repo.configure(repo.options.value.saveTheme(saved))
  }

  private companion object {
    const val STATE_ID = "draft_id"
    const val STATE_NAME = "draft_name"
    const val STATE_PRIMARY = "draft_primary"
    const val STATE_ACCENT = "draft_accent"
    const val STATE_EDITING_ACCENT = "draft_editing_accent"
  }
}
