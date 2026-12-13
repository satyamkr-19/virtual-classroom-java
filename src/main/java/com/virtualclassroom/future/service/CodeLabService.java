package com.virtualclassroom.future.service;

import com.virtualclassroom.future.model.CodeLabRun;
import com.virtualclassroom.future.repository.CodeLabRunRepository;
import com.virtualclassroom.model.User;
import org.springframework.stereotype.Service;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class CodeLabService {

    private final CodeLabRunRepository runRepository;

    public CodeLabService(CodeLabRunRepository runRepository) {
        this.runRepository = runRepository;
    }

    public List<CodeLabRun> getRecentRuns(Long userId) {
        return runRepository.findTop10ByUserIdOrderByExecutedAtDesc(userId);
    }

    public CodeLabRun compileAndRunJava(User user, String title, String sourceCode) {
        CodeLabRun run = new CodeLabRun();
        run.setUser(user);
        run.setTitle(title == null || title.isBlank() ? "Java Snippet" : title.trim());
        run.setSourceCode(sourceCode);

        if (sourceCode == null || sourceCode.isBlank()) {
            run.setSuccess(false);
            run.setOutput("Source code cannot be empty.");
            return runRepository.save(run);
        }

        // Basic sandbox guard against destructive OS/process calls in student snippets
        String lower = sourceCode.toLowerCase();
        if (lower.contains("processbuilder") || lower.contains("runtime.getruntime")
                || lower.contains("system.exit") || lower.contains("files.delete")) {
            run.setSuccess(false);
            run.setOutput("Blocked by Code Lab Sandbox: Process/file-deletion APIs are disabled.");
            return runRepository.save(run);
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            run.setSuccess(false);
            run.setOutput("JDK JavaCompiler is unavailable in this runtime.");
            return runRepository.save(run);
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("vc-codelab-");
            Path javaFile = tempDir.resolve("Main.java");
            Files.writeString(javaFile, sourceCode, StandardCharsets.UTF_8);

            ByteArrayOutputStream compileErr = new ByteArrayOutputStream();
            int compileResult = compiler.run(null, null, compileErr, javaFile.toString());
            if (compileResult != 0) {
                run.setSuccess(false);
                run.setOutput("Compilation Error:\n" + compileErr.toString(StandardCharsets.UTF_8));
                return runRepository.save(run);
            }

            ProcessBuilder pb = new ProcessBuilder("java", "-Xmx128m", "-cp", tempDir.toString(), "Main");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                run.setSuccess(false);
                run.setOutput("Execution timed out after 5 seconds.");
                return runRepository.save(run);
            }

            String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            run.setSuccess(process.exitValue() == 0);
            run.setOutput(stdout.isBlank() ? "(Program exited with code " + process.exitValue() + ", no output)" : stdout);
            return runRepository.save(run);
        } catch (Exception ex) {
            run.setSuccess(false);
            run.setOutput("Runner Error: " + ex.getMessage());
            return runRepository.save(run);
        } finally {
            deleteTempDir(tempDir);
        }
    }

    public AutoGradeResult compileAndTestJava(String sourceCode, String testSpec, int maxMarks) {
        if (sourceCode == null || sourceCode.isBlank()) {
            return new AutoGradeResult(false, 0, 1, 0, "Source code cannot be empty.");
        }
        String lower = sourceCode.toLowerCase();
        if (lower.contains("processbuilder") || lower.contains("runtime.getruntime")
                || lower.contains("system.exit") || lower.contains("files.delete")) {
            return new AutoGradeResult(false, 0, 1, 0,
                    "Blocked by Code Lab Sandbox: Process/file-deletion APIs are disabled.");
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return new AutoGradeResult(false, 0, 1, 0, "JDK JavaCompiler is unavailable in this runtime.");
        }

        List<TestCase> cases = parseTestCases(testSpec);
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("vc-autograde-");
            Path javaFile = tempDir.resolve("Main.java");
            Files.writeString(javaFile, sourceCode, StandardCharsets.UTF_8);

            ByteArrayOutputStream compileErr = new ByteArrayOutputStream();
            int compileResult = compiler.run(null, null, compileErr, javaFile.toString());
            if (compileResult != 0) {
                return new AutoGradeResult(false, 0, cases.size(), 0,
                        "Compilation Error: " + compileErr.toString(StandardCharsets.UTF_8).trim());
            }

            int passed = 0;
            StringBuilder details = new StringBuilder();
            for (int i = 0; i < cases.size(); i++) {
                TestCase tc = cases.get(i);
                ProcessBuilder pb = new ProcessBuilder("java", "-Xmx128m", "-cp", tempDir.toString(), "Main");
                pb.redirectErrorStream(true);
                Process process = pb.start();
                if (!tc.stdin().isEmpty()) {
                    try (OutputStream os = process.getOutputStream()) {
                        os.write((tc.stdin() + "\n").getBytes(StandardCharsets.UTF_8));
                        os.flush();
                    }
                } else {
                    process.getOutputStream().close();
                }

                boolean finished = process.waitFor(5, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    details.append("Case #").append(i + 1).append(": TIMEOUT; ");
                    continue;
                }
                String actual = normalizeOutput(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                String expected = normalizeOutput(tc.expected());
                boolean ok = process.exitValue() == 0 && actual.equals(expected);
                if (ok) {
                    passed++;
                    details.append("Case #").append(i + 1).append(": PASS; ");
                } else {
                    details.append("Case #").append(i + 1)
                           .append(": FAIL (expected '").append(expected)
                           .append("', got '").append(actual).append("'); ");
                }
            }

            int awarded = cases.isEmpty() ? 0 : (int) Math.round((passed * (double) Math.max(1, maxMarks)) / cases.size());
            String summary = String.format("Auto-Graded %d/%d test cases passed (%d/%d marks). %s",
                    passed, cases.size(), awarded, maxMarks, details.toString().trim());
            return new AutoGradeResult(true, passed, cases.size(), awarded, summary);
        } catch (Exception ex) {
            return new AutoGradeResult(false, 0, cases.size(), 0, "Runner Error: " + ex.getMessage());
        } finally {
            deleteTempDir(tempDir);
        }
    }

    private List<TestCase> parseTestCases(String testSpec) {
        if (testSpec == null || testSpec.isBlank()) {
            return List.of(new TestCase("", ""));
        }
        String trimmed = testSpec.trim();
        if (!trimmed.contains("=>")) {
            return List.of(new TestCase("", trimmed));
        }
        List<TestCase> list = new ArrayList<>();
        for (String line : trimmed.split("\\r?\\n")) {
            if (line.isBlank()) continue;
            int idx = line.indexOf("=>");
            if (idx >= 0) {
                String in = line.substring(0, idx).trim().replace("\\n", "\n");
                String out = line.substring(idx + 2).trim().replace("\\n", "\n");
                list.add(new TestCase(in, out));
            } else {
                list.add(new TestCase("", line.trim()));
            }
        }
        return list.isEmpty() ? List.of(new TestCase("", trimmed)) : list;
    }

    private String normalizeOutput(String raw) {
        return raw == null ? "" : raw.replace("\r\n", "\n").trim();
    }

    private void deleteTempDir(Path tempDir) {
        if (tempDir != null) {
            try (var walk = Files.walk(tempDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            } catch (IOException ignored) {}
        }
    }

    private record TestCase(String stdin, String expected) {}

    public record AutoGradeResult(boolean compiled, int passedCount, int totalCount, int awardedMarks, String report) {}
}
