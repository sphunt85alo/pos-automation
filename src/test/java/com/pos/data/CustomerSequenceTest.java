package com.pos.data;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

public class CustomerSequenceTest {
    @Test public void numberingStartsAtOneAndResumesFromPersistedState() throws Exception {
        var directory = Files.createTempDirectory("customer-sequence-test-");
        var file = directory.resolve("sequence");
        try {
            Assert.assertEquals(CustomerSequence.next(file), 1L);
            Assert.assertEquals(CustomerSequence.next(file), 2L);
            Assert.assertEquals(Files.readString(file), "2");
            Files.writeString(file, "41");
            Assert.assertEquals(CustomerSequence.next(file), 42L, "Read the saved number on every reservation");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
    }

    @Test public void concurrentReservationsDoNotReuseNumbers() throws Exception {
        var directory = Files.createTempDirectory("customer-sequence-test-");
        var file = directory.resolve("sequence");
        try (var executor = Executors.newFixedThreadPool(4)) {
            var tasks = new ArrayList<Callable<Long>>();
            for (int i = 0; i < 20; i++) tasks.add(() -> CustomerSequence.next(file));
            var numbers = new HashSet<Long>();
            for (var result : executor.invokeAll(tasks)) Assert.assertTrue(numbers.add(result.get()));
            Assert.assertEquals(numbers.size(), 20);
            Assert.assertEquals(CustomerSequence.next(file), 21L);
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
    }

    @Test public void invalidStateFailsInsteadOfRestartingAndReusingNames() throws Exception {
        var directory = Files.createTempDirectory("customer-sequence-test-");
        var file = directory.resolve("sequence");
        try {
            for (String invalid : new String[] {"bad", "-1", Long.toString(Long.MAX_VALUE)}) {
                Files.writeString(file, invalid);
                Assert.expectThrows(IllegalStateException.class, () -> CustomerSequence.next(file));
                Assert.assertEquals(Files.readString(file), invalid);
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
    }
}
