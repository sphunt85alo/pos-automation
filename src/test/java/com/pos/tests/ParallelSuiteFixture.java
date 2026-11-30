package com.pos.tests;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.concurrent.atomic.AtomicInteger;

/** Invoked only by ExecutionPolicyTest with a configuration that must fail before device startup. */
public class ParallelSuiteFixture extends SessionStartupFixture {
    @Test public void regularInvocation() { recordInvocation(); }
}

abstract class SessionStartupFixture extends BaseTest {
    int startupCalls;
    final AtomicInteger bodyCalls = new AtomicInteger();

    @Override
    void startSession(String udid) {
        startupCalls++;
        throw new IllegalStateException("The execution policy fixture reached session startup");
    }

    void recordInvocation() {
        bodyCalls.incrementAndGet();
    }
}

class PooledInvocationsFixture extends SessionStartupFixture {
    @Test(invocationCount = 2, threadPoolSize = 2)
    public void pooledInvocation() { recordInvocation(); }
}

class ParallelProviderFixture extends SessionStartupFixture {
    @DataProvider(parallel = true)
    public Object[][] parallelRows() { return new Object[][] {{1}, {2}}; }

    @Test(dataProvider = "parallelRows")
    public void providedInvocation(int row) { recordInvocation(); }
}
