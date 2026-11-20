package com.pos.drivers;

import org.openqa.selenium.json.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** macOS-only recovery of an installed runner. Never uninstalls WDA or resets the POS app. */
final class WdaRunnerRecovery {
    private WdaRunnerRecovery() { }

    static void restart(String udid) {
        if (!System.getProperty("os.name").startsWith("Mac"))
            throw new IllegalStateException("Installed WDA runner recovery requires macOS devicectl");
        Map<?, ?> processes = new Json().toType(command(List.of("device", "info", "processes",
                "--device", udid)), Map.class);
        long pid = runnerPid(processes);
        if (pid == 0) throw new IllegalStateException("No installed WDA runner process was found; recovery stopped");
        command(List.of("device", "process", "terminate", "--device", udid, "--pid", Long.toString(pid)));
        // Appium starts the installed runner on the next session attempt with useNewWDA=false.
    }

    static long runnerPid(Map<?, ?> document) {
        if (!(document.get("result") instanceof Map<?, ?> result)
                || !(result.get("runningProcesses") instanceof List<?> processes))
            throw new IllegalStateException("devicectl did not return a process list");
        long pid = 0;
        for (Object item : processes) {
            if (!(item instanceof Map<?, ?> process)) continue;
            String executable = String.valueOf(process.get("executable"));
            if (!executable.endsWith("/WebDriverAgentRunner-Runner.app/WebDriverAgentRunner-Runner")) continue;
            if (pid != 0) throw new IllegalStateException("Multiple WDA runners found; refusing ambiguous recovery");
            if (!(process.get("processIdentifier") instanceof Number number) || number.longValue() <= 0)
                throw new IllegalStateException("Invalid WDA runner process identifier");
            pid = number.longValue();
        }
        return pid;
    }

    private static String command(List<String> arguments) {
        Path output = null;
        Path errors = null;
        Process process = null;
        try {
            output = Files.createTempFile("wda-recovery-", ".json");
            errors = Files.createTempFile("wda-recovery-", ".stderr");
            var command = new java.util.ArrayList<>(List.of("/usr/bin/xcrun", "devicectl"));
            command.addAll(arguments);
            command.addAll(List.of("--timeout", "20", "--json-output", "-"));
            process = new ProcessBuilder(command).redirectOutput(output.toFile())
                    .redirectError(errors.toFile()).start();
            if (!process.waitFor(25, TimeUnit.SECONDS))
                throw new IllegalStateException("devicectl WDA recovery timed out");
            if (process.exitValue() != 0)
                throw new IllegalStateException("devicectl WDA recovery failed; verify device pairing and unlock state");
            return Files.readString(output);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WDA recovery interrupted", error);
        } catch (IOException error) {
            throw new IllegalStateException("Unable to execute devicectl WDA recovery", error);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            for (Path path : new Path[]{output, errors}) {
                if (path != null) {
                    try { Files.deleteIfExists(path); }
                    catch (IOException ignored) { /* Best-effort temporary diagnostic cleanup. */ }
                }
            }
        }
    }
}
