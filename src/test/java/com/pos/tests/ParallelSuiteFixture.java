package com.pos.tests;

import org.testng.annotations.Test;

/** Invoked only by ExecutionPolicyTest with a parallel suite that must fail before device startup. */
public class ParallelSuiteFixture extends BaseTest {
    @Test public void mustNeverRun() { throw new AssertionError("Parallel fixture must be rejected before execution"); }
}
