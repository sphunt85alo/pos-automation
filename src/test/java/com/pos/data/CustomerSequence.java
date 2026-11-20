package com.pos.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** A shared, persistent sequence for generated customer names, including separate Maven runs. */
final class CustomerSequence {
    private CustomerSequence() { }

    // Synchronization avoids overlapping locks within this JVM; the file lock covers other JVMs.
    static synchronized long next(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        try {
            Files.createDirectories(absolute.getParent());
            try (FileChannel channel = FileChannel.open(absolute, StandardOpenOption.CREATE,
                    StandardOpenOption.READ, StandardOpenOption.WRITE);
                 var lock = channel.lock()) {
                if (channel.size() > 32) throw new IllegalStateException("Invalid customer sequence file: " + absolute);
                ByteBuffer input = ByteBuffer.allocate((int) channel.size());
                while (input.hasRemaining() && channel.read(input) != -1) { }
                String text = new String(input.array(), StandardCharsets.US_ASCII).trim();
                long previous;
                try { previous = text.isEmpty() ? 0 : Long.parseLong(text); }
                catch (NumberFormatException invalid) {
                    throw new IllegalStateException("Invalid customer sequence file: " + absolute, invalid);
                }
                if (previous < 0 || previous == Long.MAX_VALUE)
                    throw new IllegalStateException("Invalid or exhausted customer sequence file: " + absolute);
                long next = previous + 1;
                ByteBuffer output = StandardCharsets.US_ASCII.encode(Long.toString(next));
                channel.position(0);
                channel.truncate(0);
                while (output.hasRemaining()) channel.write(output);
                channel.force(true);
                return next;
            }
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot reserve the next customer number in " + absolute, error);
        }
    }
}
