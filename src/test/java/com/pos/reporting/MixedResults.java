package com.pos.reporting;
import org.testng.annotations.Test;
import org.testng.SkipException;
public class MixedResults {
    @Test public void pass() { }
    @Test public void fail() { throw new AssertionError("private customer detail"); }
    @Test public void skip() { throw new SkipException("skip"); }
}
