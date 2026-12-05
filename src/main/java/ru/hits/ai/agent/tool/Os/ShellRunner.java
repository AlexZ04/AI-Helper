package ru.hits.ai.agent.tool.os;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Единая точка запуска процессов. Ограничивает время, вывод, окружение. */
@Component
public final class ShellRunner {
    public static final Path WORKSPACE = Path.of("/workspace");
    public static final int MAX_OUTPUT_BYTES = 256 * 1024;   // 256 KB на stdout/stderr
    public static final int DEFAULT_TIMEOUT_SEC = 90;

    private final ObjectMapper objectMapper;

    @Value("${ai-helper.sandbox.container}")
    private String container;

    @Value("${ai-helper.sandbox.docker-context}")
    private String dockerContext;

    public ShellRunner(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record Result(int exitCode, String stdout, String stderr,
                         boolean truncated, long durationMs) {}

    public Result run(String command, String shell, String cwd, Map<String,String> env,
                      long timeoutSec) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("docker"));
        if (!dockerContext.isBlank()) cmd.addAll(List.of("--context", dockerContext));
        cmd.addAll(List.of("exec", "-i", container, "python3", "/usr/local/bin/sandbox-run.py"));

        byte[] request = objectMapper.writeValueAsBytes(Map.of(
                "command", command, "shell", shell, "cwd", cwd, "env", env, "timeout_sec", timeoutSec));

        long start = System.nanoTime();
        Process p = new ProcessBuilder(cmd).start();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<byte[]> outF = pool.submit(() -> readCapped(p.getInputStream()));
            Future<byte[]> errF = pool.submit(() -> readCapped(p.getErrorStream()));

            try (OutputStream stdin = p.getOutputStream()) {
                stdin.write(request);
            }

            boolean finished = p.waitFor(timeoutSec + 10, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                p.waitFor(2, TimeUnit.SECONDS);
            }
            byte[] out = readOutput(outF);
            byte[] err = readOutput(errF);

            long dur = (System.nanoTime() - start) / 1_000_000;
            boolean trunc = out.length >= MAX_OUTPUT_BYTES || err.length >= MAX_OUTPUT_BYTES;

            return new Result(finished ? p.exitValue() : -1,
                    new String(out, StandardCharsets.UTF_8),
                    new String(err, StandardCharsets.UTF_8),
                    trunc, dur);
        } finally {
            if (p.isAlive()) p.destroyForcibly();
            pool.shutdownNow();
        }
    }

    public Result runOp(Map<String,Object> request) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("docker"));
        if (!dockerContext.isBlank()) cmd.addAll(List.of("--context", dockerContext));
        cmd.addAll(List.of("exec", "-i", container, "python3", "/usr/local/bin/sandbox-run.py"));

        byte[] body = objectMapper.writeValueAsBytes(request);

        long start = System.nanoTime();
        Process p = new ProcessBuilder(cmd).start();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<byte[]> outF = pool.submit(() -> readCapped(p.getInputStream()));
            Future<byte[]> errF = pool.submit(() -> readCapped(p.getErrorStream()));

            try (OutputStream stdin = p.getOutputStream()) { stdin.write(body); }

            boolean finished = p.waitFor(DEFAULT_TIMEOUT_SEC + 10, TimeUnit.SECONDS);
            if (!finished) { p.destroyForcibly(); p.waitFor(2, TimeUnit.SECONDS); }

            byte[] out = readOutput(outF);
            byte[] err = readOutput(errF);

            long dur = (System.nanoTime() - start) / 1_000_000;
            boolean trunc = out.length >= MAX_OUTPUT_BYTES || err.length >= MAX_OUTPUT_BYTES;

            return new Result(finished ? p.exitValue() : -1,
                    new String(out, StandardCharsets.UTF_8),
                    new String(err, StandardCharsets.UTF_8),
                    trunc, dur);
        } finally {
            if (p.isAlive()) p.destroyForcibly();
            pool.shutdownNow();
        }
    }

    private static byte[] readOutput(Future<byte[]> output) throws InterruptedException {
        try {
            return output.get(2, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            return new byte[0];
        }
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