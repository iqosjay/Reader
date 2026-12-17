package com.roy.android.reader.common.util;

import org.junit.Test;

public final class MyLoggerTest {
  @Test
  public void loggingIsSafeBeforeAppLoadsReader() {
    // A host JVM has neither libreader nor a working Android Log implementation.
    MyLogger.verbose("early startup");
    MyLogger.debug("Reader", "early startup");
    MyLogger.info("early startup");
    MyLogger.warn("Reader", "early startup");
    MyLogger.error("Reader", "early startup", new IllegalStateException());
  }

  @Test
  public void missingNativeEntryPointLeavesLoggingDisabled() {
    MyLogger.initialize();
    MyLogger.error("Reader", "native logger unavailable", new UnsatisfiedLinkError());
  }
}
