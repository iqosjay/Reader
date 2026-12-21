package com.roy.android.reader.common.transfer;

import java.io.Closeable;
import java.nio.charset.StandardCharsets;

public final class TransferServer implements Closeable {
  public interface Listener {
    byte[] pair();
    int status(final String token);
    boolean save(final long id, final int fd, final String filename);
  }

  private final Listener listener;
  private final int port;
  private long handle;
  private boolean running;

  public TransferServer(final long network, final String address, final String directory, final byte[][] resources, final Listener listener) {
    this.listener = listener;
    handle = nativeCreate(network, address.getBytes(StandardCharsets.UTF_8), directory.getBytes(StandardCharsets.UTF_8), resources);
    port = 0 == handle ? 0 : nativePort(handle);
  }

  public int getPort() {
    return port;
  }

  public boolean run() {
    final long handleCurrent;
    synchronized (this) {
      if (running || 0 == handle) {
        return false;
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

  public synchronized void complete(final long id, final int result) {
    if (0 != handle && running) {
      nativeComplete(handle, id, result);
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

  private byte[] pair() {
    return listener.pair();
  }

  private int status(final String token) {
    return listener.status(token);
  }

  private boolean save(final long id, final int fd, final String filename) {
    return listener.save(id, fd, filename);
  }

  private native long nativeCreate(final long network, final byte[] address, final byte[] directory, final byte[][] resources);
  private native int nativePort(final long handle);
  private native boolean nativeRun(final long handle);
  private native void nativeComplete(final long handle, final long id, final int result);
  private native void nativeStop(final long handle);
  private native void nativeDestroy(final long handle);
}
