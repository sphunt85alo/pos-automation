package com.pos.reporting;
import org.testng.annotations.*;
public class SetupFailure {
    @BeforeClass public void setup() { throw new IllegalStateException("private customer detail"); }
    @Test public void sale() { }
}
