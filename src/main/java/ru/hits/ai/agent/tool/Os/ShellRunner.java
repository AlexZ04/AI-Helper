package ru.hits.ai.agent.tool.Os;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Единая точка запуска процессов. Ограничивает время, вывод, окружение. */
public final class ShellRunner {
    public static final Path WORKSPACE = Path.of("/workspace");
    public static final int MAX_OUTPUT_BYTES = 256 * 1024;   // 256 KB на stdout/stderr
    public static final long DEFAULT_TIMEOUT_SEC = 30;

    public record Result(int exitCode, String stdout, String stderr,
                         boolean truncated, long durationMs) {}

    public static Result run(List<String> cmd, Path cwd, Map<String,String> env,
                             long timeoutSec) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(cwd.toFile());
        pb.redirectErrorStream(false);

        // Минимальное окружение — не наследуем хостовое
        Map<String,String> e = pb.environment();
        e.clear();
        e.put("PATH", "/usr/local/bin:/usr/bin:/bin");
        e.put("HOME", "/workspace");
        e.put("TMPDIR", "/workspace/tmp");
        e.put("LANG", "C.UTF-8");
        if (env != null) e.putAll(env);

        long start = System.nanoTime();
        Process p = pb.start();
        p.getOutputStream().close(); // stdin закрыт — команда не должна ждать ввода

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<byte[]> outF = pool.submit(() -> readCapped(p.getInputStream()));
        Future<byte[]> errF = pool.submit(() -> readCapped(p.getErrorStream()));

        boolean finished = p.waitFor(timeoutSec, TimeUnit.SECONDS);
        if (!finished) {
            p.destroyForcibly();
            p.waitFor(2, TimeUnit.SECONDS);
        }
        byte[] out, err;
        try { out = outF.get(2, TimeUnit.SECONDS); } catch (Exception ex) { out = new byte[0]; }
        try { err = errF.get(2, TimeUnit.SECONDS); } catch (Exception ex) { err = new byte[0]; }
        pool.shutdownNow();

        long dur = (System.nanoTime() - start) / 1_000_000;
        boolean trunc = out.length >= MAX_OUTPUT_BYTES || err.length >= MAX_OUTPUT_BYTES;

        return new Result(finished ? p.exitValue() : -1,
                new String(out, StandardCharsets.UTF_8),
                new String(err, StandardCharsets.UTF_8),
                trunc, dur);
    }

    private static byte[] readCapped(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) {
            int remain = MAX_OUTPUT_BYTES - buf.size();
            if (remain <= 0) { // дочитываем вхолостую, чтобы процесс не завис на pipe
                while (in.read(chunk) != -1) { /* drain */ }
                break;
            }
            buf.write(chunk, 0, Math.min(n, remain));
        }
        return buf.toByteArray();
    }

    /** Проверка, что путь остаётся внутри /workspace. */
    public static Path safeResolve(String rel) {
        Path p = WORKSPACE.resolve(rel).normalize();
        if (!p.startsWith(WORKSPACE))
            throw new IllegalArgumentException("path escapes /workspace: " + rel);
        return p;
    }
}