# JNI resolves the Java owner and method names through exported C symbols.
-keep class com.roy.android.reader.common.util.MyLogger {
  private static native boolean isNativeLogcatEnabled();
}
-keep class com.roy.android.reader.common.transfer.DirectTransfer {
  private native <methods>;
  private byte[] transform(int, byte[], boolean);
  private boolean acceptName(byte[]);
  private void progress(long);
}
-keep class com.roy.android.reader.common.transfer.TransferServer {
  private native <methods>;
  private byte[] pair();
  private int status(java.lang.String);
  private boolean save(long, int, java.lang.String);
}
-keep class com.roy.android.reader.common.sqlite.SQLiteDatabase {
  private static native <methods>;
}
-keep class com.roy.android.reader.common.sqlite.SQLiteStatement {
  private static native <methods>;
}
-keep class com.roy.android.reader.common.sqlite.SQLiteCursor {
  private static native <methods>;
}
# FindClass and ThrowNew use this class name and constructor directly.
-keep class com.roy.android.reader.common.sqlite.SQLiteException {
  public <init>(java.lang.String);
}
