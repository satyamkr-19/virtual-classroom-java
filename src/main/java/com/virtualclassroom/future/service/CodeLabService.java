package com.virtualclassroom.future.service;

import com.virtualclassroom.future.model.CodeLabRun;
import com.virtualclassroom.future.repository.CodeLabRunRepository;
import com.virtualclassroom.model.User;
import org.springframework.stereotype.Service;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
            if (tempDir != null) {
                try (var walk = Files.walk(tempDir)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                    });
                } catch (IOException ignored) {}
            }
        }
    }
}
