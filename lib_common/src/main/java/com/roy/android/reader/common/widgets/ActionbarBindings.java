package com.roy.android.reader.common.widgets;

import androidx.databinding.BindingAdapter;

public final class ActionbarBindings {
  private ActionbarBindings() {}

  @BindingAdapter("bar_title")
  public static void setTitle(final Actionbar bar, final CharSequence title) {
    bar.setTitle(title);
  }

  @BindingAdapter("bar_subtitle")
  public static void setSubtitle(final Actionbar bar, final CharSequence subtitle) {
    bar.setSubtitle(subtitle);
  }
}
