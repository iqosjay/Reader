package com.roy.android.reader.common.sqlite;

import androidx.annotation.Keep;

@Keep
public final class SQLiteException extends RuntimeException {
  public SQLiteException(final String message) {
    super(message);
  }

  public SQLiteException(final Throwable cause) {
    super(cause);
  }
}
