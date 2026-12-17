package com.roy.android.reader.common.util;

import android.util.Log;

/**
 * Keep diagnostic messages and exception details out of release builds.
 */
public final class MyLogger {
  private static final String TAG = "Reader";
  private static volatile boolean logcatEnabled;

  private MyLogger() {}

  // App loads libreader before this call. Earlier callers must never enter JNI.
  public static void initialize() {
    try {
      logcatEnabled = isNativeLogcatEnabled();
    } catch (final Throwable x) {
      if (!(x instanceof UnsatisfiedLinkError)) {
        throw x;
      }
      // An older library may lack this optional entry point.
      logcatEnabled = false;
    }
  }

  public static void verbose(final String message) {
    verbose(TAG, message, null);
  }

  public static void verbose(final String tag, final String message) {
    verbose(tag, message, null);
  }

  public static void verbose(final String tag, final String message, final Throwable cause) {
    if (logcatEnabled) {
      Log.v(tag, message, cause);
    }
  }

  public static void debug(final String message) {
    debug(TAG, message, null);
  }

  public static void debug(final String tag, final String message) {
    debug(tag, message, null);
  }

  public static void debug(final String tag, final String message, final Throwable cause) {
    if (logcatEnabled) {
      Log.d(tag, message, cause);
    }
  }

  public static void info(final String message) {
    info(TAG, message, null);
  }

  public static void info(final String tag, final String message) {
    info(tag, message, null);
  }

  public static void info(final String tag, final String message, final Throwable cause) {
    if (logcatEnabled) {
      Log.i(tag, message, cause);
    }
  }

  public static void warn(final String message) {
    warn(TAG, message, null);
  }

  public static void warn(final String tag, final String message) {
    warn(tag, message, null);
  }

  public static void warn(final String tag, final String message, final Throwable cause) {
    if (logcatEnabled) {
      Log.w(tag, message, cause);
    }
  }

  public static void error(final String message) {
    error(TAG, message, null);
  }

  public static void error(final String tag, final String message) {
    error(tag, message, null);
  }

  public static void error(final String tag, final String message, final Throwable cause) {
    if (logcatEnabled) {
      Log.e(tag, message, cause);
    }
  }

  private static native boolean isNativeLogcatEnabled();
}
