package dev.voicemusic;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;

/** Runs capture.ps1 and turns its 48 kHz stereo PCM into 20 ms mono frames. */
final class SpotifyCapture {
    private final ArrayBlockingQueue<short[]> frames = new ArrayBlockingQueue<>(10);
    private volatile Process process;

    short[] poll() {
        return frames.poll();
    }

    synchronized void stop() {
        if (process != null) process.destroy();
        process = null;
        frames.clear();
    }

    synchronized void start(Consumer<String> say) {
        stop();
        try (InputStream script = SpotifyCapture.class.getResourceAsStream("/capture.ps1")) {
            Path file = Files.createTempFile("voicemusic", ".ps1");
            file.toFile().deleteOnExit();
            Files.copy(script, file, StandardCopyOption.REPLACE_EXISTING);
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-MTA", "-ExecutionPolicy", "Bypass",
                    "-File", file.toString()).start();
            process = p;
            thread(() -> read(p));
            thread(() -> {
                try (BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = err.readLine()) != null) {
                        System.out.println("[voicemusic] " + line);
                        if (line.startsWith("MSG ")) say.accept(line.substring(4));
                    }
                } catch (IOException ignored) {
                }
            });
            say.accept("Starting...");
        } catch (IOException e) {
            say.accept("Couldn't start capture: " + e.getMessage());
        }
    }

    private void read(Process p) {
        byte[] raw = new byte[960 * 4];
        try (DataInputStream in = new DataInputStream(p.getInputStream())) {
            while (process == p) {
                in.readFully(raw);
                short[] mono = new short[960];
                boolean sound = false;
                for (int i = 0; i < 960; i++) {
                    int o = i * 4;
                    short left = (short) ((raw[o] & 0xFF) | (raw[o + 1] << 8));
                    short right = (short) ((raw[o + 2] & 0xFF) | (raw[o + 3] << 8));
                    mono[i] = (short) ((left + right) / 2);
                    sound |= mono[i] != 0;
                }
                if (!sound) continue; // paused: send nothing
                while (!frames.offer(mono)) frames.poll();
            }
        } catch (IOException ignored) {
            // the capture process ended
        }
    }

    private static void thread(Runnable task) {
        Thread t = new Thread(task, "voicemusic");
        t.setDaemon(true);
        t.start();
    }
}
