package com.ingsis.snippetManager.engine.printscript;

import builtin.DefaultFunctionRegistry;
import charstream.CharStream;
import charstream.StreamCharReader;
import com.ingsis.snippetManager.engine.ExecutionIO;
import com.ingsis.snippetManager.engine.LanguageEngine;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.runner.CollectingEmitter;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import environment.Environment;
import interpreter.DefaultInterpreter;
import interpreter.Interpreter;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lexer.Lexer;
import result.Result;
import semantic.SemanticChecker;
import semantic.environment.SemanticEnvironment;
import service.FormatService;
import service.LintService;
import service.ValidationService;
import syntactic.parser.ParserFactory;
import tokenstream.LazyTokenStream;
import tokenstream.TokenStream;
import version.Version;

/**
 * Adapter between the platform and the PrintScript library published by
 * IngsisPrintScript2026/PrintScript. It follows the same approach as the TCK adapter
 * (printscript--tck CustomImplementationFactory): every operation delegates to the engine module
 * services (ValidationService, FormatService, LintService) and turns errors, including the JVM's,
 * into an error result instead of letting them escape.
 *
 * <p>Execution is the only case that doesn't go through ExecuteService: that service always reads
 * environment variables from System.getenv, and here they have to come from the request (snippet
 * tests) without exposing the server's environment. So we build the same interpreter it builds,
 * swapping in the input and env providers.
 *
 * <p>Stateless and thread-safe: each call builds its own pipeline (the Redis consumers run in
 * parallel).
 */
public class PrintScriptEngine implements LanguageEngine {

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
            Version parsedVersion = Version.fromString(version);
            Result<SemanticEnvironment> result =
                    interpreter(parsedVersion, io)
                            .interpret(tokens(code), new SemanticEnvironment(), new Environment());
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

    private static Interpreter interpreter(Version version, ExecutionIO io) {
        Map<String, String> snippetEnv = io.envs() == null ? Map.of() : new HashMap<>(io.envs());
        return new DefaultInterpreter(
                ParserFactory.createParser(version),
                new SemanticChecker(version),
                io.output()::emit,
                new DefaultFunctionRegistry(io.input()::readInput, snippetEnv::get));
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

    private static TokenStream tokens(String code) {
        InputStreamReader reader = new InputStreamReader(toStream(code), StandardCharsets.UTF_8);
        return new LazyTokenStream(new Lexer(new CharStream(new StreamCharReader(reader))));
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
