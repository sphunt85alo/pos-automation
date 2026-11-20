package com.pos.drivers;

import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;
import java.util.Map;

public class WdaRunnerRecoveryTest {
    private static Map<String, Object> runner(int pid) {
        return Map.of("processIdentifier", pid, "executable",
                "file:///private/var/containers/Bundle/Application/id/WebDriverAgentRunner-Runner.app/WebDriverAgentRunner-Runner");
    }

    @Test public void selectsOnlyTheRunnerAndRejectsAmbiguity() {
        Assert.assertEquals(WdaRunnerRecovery.runnerPid(Map.of("result", Map.of("runningProcesses",
                List.of(Map.of("processIdentifier", 1, "executable", "/Shopify POS.app/POS"), runner(42))))), 42);
        Assert.expectThrows(IllegalStateException.class, () -> WdaRunnerRecovery.runnerPid(
                Map.of("result", Map.of("runningProcesses", List.of(runner(42), runner(43))))));
    }

    @Test public void rejectsInvalidProcessDataWithoutSelectingAnotherApp() {
        Assert.assertEquals(WdaRunnerRecovery.runnerPid(Map.of("result", Map.of("runningProcesses", List.of()))), 0);
        Assert.expectThrows(IllegalStateException.class, () -> WdaRunnerRecovery.runnerPid(Map.of()));
        Assert.expectThrows(IllegalStateException.class, () -> WdaRunnerRecovery.runnerPid(
                Map.of("result", Map.of("runningProcesses", List.of(runner(-1))))));
    }
}
