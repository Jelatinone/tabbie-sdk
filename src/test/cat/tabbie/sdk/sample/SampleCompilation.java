package cat.tabbie.sdk.sample;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

import cat.tabbie.sdk.registry.processor.RuleProcessor;
import lombok.NonNull;

/**
 * The compilation of a bad sample with the SDK's processor, as a module's
 * source is compiled, and the errors its rules reported. A bad sample is data, kept in
 * the tests' resources under {@code samples/<rule>/}, since compiling it with
 * the tests would fail them.
 *
 * @param errors each error reported, as the compiler words it, in order
 */
public record SampleCompilation(@NonNull List<String> errors) {

  /**
   * Copies the errors.
   */
  public SampleCompilation {
    errors = List.copyOf(errors);
  }

  /**
   * Compiles a bad sample from the tests' resources, against the SDK and
   * everything the tests see, with the SDK's processor.
   *
   * @param resource the sample's path in the resources, such as
   *                 {@code samples/Build.NothingBeforeOrAfter/Prebuilt.java}
   * @return what compiling it reported
   * @throws IOException when the sample can't be read, or the compiler can't
   *                     write its output
   */
  public static SampleCompilation of(@NonNull String resource) throws IOException {
    String source;
    try (InputStream stream = SampleCompilation.class.getClassLoader().getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IOException(String.format("No sample is at %s.", resource));
      }
      source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
    Path work = Files.createTempDirectory("sample");
    Path file = work.resolve(Path.of(resource).getFileName().toString());
    Files.writeString(file, source);
    Path output = Files.createDirectories(work.resolve("classes"));
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
      var task = compiler.getTask(null, files, diagnostics,
          List.of("-d", output.toString(), "-classpath", classpath()), null,
          files.getJavaFileObjects(file));
      task.setProcessors(List.of(new RuleProcessor()));
      task.call();
    } finally {
      try (Stream<Path> made = Files.walk(work)) {
        made.sorted((first, second) -> second.compareTo(first)).map(Path::toFile).forEach(File::delete);
      }
    }
    return new SampleCompilation(diagnostics.getDiagnostics().stream()
        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
        .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
        .toList());
  }

  /**
   * Returns the classpath a sample compiles with: the tests', and the module's
   * compile classpath the build hands over, which holds what is only there
   * while a module compiles, such as Lombok's annotations.
   *
   * @return the classpath
   */
  private static String classpath() {
    String compiling = System.getProperty("tabbie.sample.classpath", "");
    String running = System.getProperty("java.class.path");
    return compiling.isEmpty() ? running : String.join(File.pathSeparator, running, compiling);
  }
}
