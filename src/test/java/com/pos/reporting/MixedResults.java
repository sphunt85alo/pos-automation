package com.pos.reporting;
import org.testng.annotations.Test;
import org.testng.SkipException;
import org.testng.annotations.Listeners;
@Listeners(RunReportListener.class)
public class MixedResults {
    @Test public void pass() { }
    @Test public void fail() { throw new AssertionError("private customer detail"); }
    @Test public void skip() { throw new SkipException("skip"); }
    @Test public void broken() { throw new IllegalStateException("private customer detail"); }
}
