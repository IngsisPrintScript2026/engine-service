package com.ingsis.snippetManager.engine.printscript;

import com.ingsis.snippetManager.engine.ExecutionIO;
import com.ingsis.snippetManager.engine.LanguageEngine;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.runner.CollectingEmitter;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import result.Result;
import service.ExecuteService;
import service.ExecutionContext;
import service.FormatService;
import service.LintService;
import service.ValidationService;
import version.Version;

/**
 * Adapter between the platform and the PrintScript library published by
 * IngsisPrintScript2026/PrintScript. The service only depends on PrintScript's engine module: every
 * operation goes through its services (ValidationService, ExecuteService, FormatService,
 * LintService), and errors, including the JVM's, become an error result instead of escaping.
 *
 * <p>Execution passes the request's envs to ExecuteService (snippet tests), so readEnv never sees
 * the server's environment.
 *
 * <p>Stateless and thread-safe: each call builds its own pipeline (the Redis consumers run in
 * parallel).
 */
@Component
public class PrintScriptEngine implements LanguageEngine {

    @Override
    public SupportedLanguage language() {
        return SupportedLanguage.PRINTSCRIPT;
    }

    /** The versions the PrintScript library understands (1.0, 1.1, 1.2...), oldest first. */
    @Override
    public List<String> versions() {
        return Arrays.stream(Version.values()).map(Version::label).toList();
    }

    @Override
    public Result<String> validate(String code, String version) {
        return guard(
                () ->
                        new ValidationService()
                                .validate(Version.fromString(version), toStream(code)));
    }

    @Override
    public RunSnippetResponseDTO execute(
            String code, String version, List<String> inputs, Map<String, String> envs) {
        CollectingEmitter emitter = new CollectingEmitter();
        Iterator<String> pendingInputs =
                List.copyOf(inputs == null ? List.of() : inputs).iterator();
        List<String> errors =
                execute(
                        code,
                        version,
                        new ExecutionIO(
                                emitter,
                                prompt -> pendingInputs.hasNext() ? pendingInputs.next() : "",
                                envs));
        return new RunSnippetResponseDTO(emitter.outputs(), errors);
    }

    @Override
    public List<String> execute(String code, String version, ExecutionIO io) {
        try {
            Result<String> result = new ExecuteService().interpret(context(code, version, io));
            String error = Results.errorOrNull(result);
            return error == null ? List.of() : List.of(error);
        } catch (OutOfMemoryError e) {
            return List.of("Java heap space");
        } catch (StackOverflowError e) {
            return List.of("Stack overflow");
        } catch (RuntimeException e) {
            return List.of(messageOf(e));
        }
    }

    /** The request's envs only: readEnv never sees the server's environment. */
    private static ExecutionContext context(String code, String version, ExecutionIO io) {
        Map<String, String> envs = io.envs() == null ? Map.of() : Map.copyOf(io.envs());
        return new ExecutionContext(
                Version.fromString(version), io.output(), io.input(), toStream(code), envs);
    }

    @Override
    public Result<String> format(String code, String version, FormatterSupportedRules rules) {
        return guard(
                () -> {
                    StringWriter writer = new StringWriter();
                    Result<String> result =
                            new FormatService()
                                    .format(
                                            Version.fromString(version),
                                            toStream(code),
                                            PrintScriptRules.formatConfig(rules),
                                            writer);
                    return result.isCorrect() ? Result.success(writer.toString()) : result;
                });
    }

    @Override
    public Result<String> analyze(String code, String version, LintSupportedRules rules) {
        return guard(
                () ->
                        new LintService()
                                .analyze(
                                        Version.fromString(version),
                                        toStream(code),
                                        PrintScriptRules.lintConfig(rules)));
    }

    private static InputStream toStream(String code) {
        return new ByteArrayInputStream(
                (code == null ? "" : code).getBytes(StandardCharsets.UTF_8));
    }

    private static Result<String> guard(java.util.function.Supplier<Result<String>> operation) {
        try {
            return operation.get();
        } catch (OutOfMemoryError e) {
            return Result.failure("Java heap space");
        } catch (StackOverflowError e) {
            return Result.failure("Stack overflow");
        } catch (RuntimeException e) {
            return Result.failure(messageOf(e));
        }
    }

    private static String messageOf(Throwable t) {
        return t.getMessage() != null ? t.getMessage() : t.toString();
    }
}
