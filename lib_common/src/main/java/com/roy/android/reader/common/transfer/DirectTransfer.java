package com.roy.android.reader.common.transfer;

import java.io.Closeable;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** One connected transfer. The caller keeps the file descriptor open until run() returns. */
public final class DirectTransfer implements Closeable {
  public interface Listener {
    void onProgress(final long bytes, final String filename);
  }

  public static final int FAILED = 0;
  public static final int DELIVERED = 1;
  public static final int EXPIRED = 2;
  public static final long MAX_SIZE = 512L * 1024 * 1024;

  private static final String CIPHER = "AES/GCM/NoPadding";
  private static final String ALGORITHM = "AES";
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;
  private static final int MAX_NAME_BYTES = 1024;

  private final SecretKeySpec key;
  private final byte[] metadata;
  private final Listener listener;
  private final int port;
  private long handle;
  private boolean running;
  private String filename = "";

  public DirectTransfer(
    final long network,
    final String local,
    final String peer,
    final int port,
    final int fd,
    final long size,
    final String name,
    final String idBook,
    final byte[] secret,
    final Listener listener
  ) {
    if (32 != secret.length || 0 >= size || MAX_SIZE < size || 64 != idBook.length()) {
      throw new IllegalArgumentException();
    }
    key = new SecretKeySpec(secret, ALGORITHM);
    metadata = ByteBuffer.allocate(Long.BYTES + 64).putLong(size).put(idBook.getBytes(StandardCharsets.US_ASCII)).array();
    this.listener = listener;
    final byte[] nameEncoded = name.getBytes(StandardCharsets.UTF_8);
    if (peer.isEmpty() && !acceptName(nameEncoded)) {
      throw new IllegalArgumentException();
    }
    handle = nativeCreate(network, local.getBytes(StandardCharsets.US_ASCII), peer.getBytes(StandardCharsets.US_ASCII), port, fd, size, nameEncoded);
    this.port = 0 == handle ? 0 : nativePort(handle);
  }

  public int getPort() {
    return port;
  }

  public String getFilename() {
    return filename;
  }

  public int run() {
    final long handleCurrent;
    synchronized (this) {
      if (running || 0 == handle) {
        return FAILED;
      }
      handleCurrent = handle;
      running = true;
    }
    try {
      return nativeRun(handleCurrent);
    } finally {
      synchronized (this) {
        running = false;
        close();
      }
    }
  }

  @Override
  public synchronized void close() {
    if (0 == handle) {
      return;
    }
    if (running) {
      nativeStop(handle);
    } else {
      nativeDestroy(handle);
      handle = 0;
    }
  }

  // Android's provider generates a fresh IV for every frame. Bind the QR metadata and
  // the frame's role/position so reordered chunks cannot be treated as valid content.
  private byte[] transform(final int sequence, final byte[] input, final boolean encrypt) {
    try {
      final Cipher cipher = Cipher.getInstance(CIPHER);
      if (encrypt) {
        cipher.init(Cipher.ENCRYPT_MODE, key);
      } else {
        if (IV_BYTES + TAG_BITS / 8 >= input.length) {
          return null;
        }
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, input, 0, IV_BYTES));
      }
      cipher.updateAAD(metadata);
      cipher.updateAAD(ByteBuffer.allocate(Integer.BYTES).putInt(sequence).array());
      if (!encrypt) {
        return cipher.doFinal(input, IV_BYTES, input.length - IV_BYTES);
      }
      final byte[] iv = cipher.getIV();
      if (IV_BYTES != iv.length) {
        return null;
      }
      final byte[] frame = new byte[IV_BYTES + input.length + TAG_BITS / 8];
      System.arraycopy(iv, 0, frame, 0, IV_BYTES);
      final int count = cipher.doFinal(input, 0, input.length, frame, IV_BYTES);
      return count + IV_BYTES == frame.length ? frame : null;
    } catch (final Throwable x) {
      if (x instanceof Error) {
        throw (Error) x;
      }
      return null;
    }
  }

  private boolean acceptName(final byte[] nameEncoded) {
    if (0 == nameEncoded.length || MAX_NAME_BYTES < nameEncoded.length) {
      return false;
    }
    try {
      final String name = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(nameEncoded)).toString();
      final String nameLowerCase = name.toLowerCase(Locale.ROOT);
      if (!nameLowerCase.endsWith(".txt") && !nameLowerCase.endsWith(".epub")) {
        return false;
      }
      for (int index = 0; index < name.length(); ++index) {
        final char value = name.charAt(index);
        if ('/' == value || '\\' == value || Character.isISOControl(value) || Character.FORMAT == Character.getType(value)) {
          return false;
        }
      }
      filename = name;
      return true;
    } catch (final Throwable x) {
      if (x instanceof Error) {
        throw (Error) x;
      }
      return false;
    }
  }

  private void progress(final long bytes) {
    listener.onProgress(bytes, filename);
  }

  private native long nativeCreate(final long network, final byte[] local, final byte[] peer, final int port, final int fd, final long size, final byte[] name);
  private native int nativePort(final long handle);
  private native int nativeRun(final long handle);
  private native void nativeStop(final long handle);
  private native void nativeDestroy(final long handle);
}
