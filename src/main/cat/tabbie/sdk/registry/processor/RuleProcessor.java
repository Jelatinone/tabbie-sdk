package cat.tabbie.sdk.registry.processor;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import javax.tools.StandardLocation;

import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.registry.Registration;
import cat.tabbie.sdk.rule.Ruling;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

/**
 * Checks a module's declarations while it compiles, and writes its
 * registration index. Each type the compiler reads, and every type nested in
 * it, is read as a {@link Type} and checked by its compile rules, each refusal
 * reported on the type with its reason's message, as the registry checks it
 * again when it loads the module. The index lists the
 * {@link Registration.Entry entries} the rules declare, such as each
 * registered type: the SDK's version, then each entry's binary name, one per
 * line.
 *
 * <p>
 * It knows no annotation. It reads every type, since a declaration may carry
 * none of the SDK's annotations, as a shape's redefinition may, and refuses
 * two entries naming one identifier. Every entry is listed together in the
 * first round with anything to list, so a type another processor generates
 * can't be listed.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class RuleProcessor extends AbstractProcessor {

  /**
   * Where the processor finds the SDK's version, written into it when the SDK
   * is built.
   */
  static String VERSION = "/META-INF/tabbie/sdk.version";

  /**
   * The types listed so far, by the identifier each is registered by.
   */
  Map<String, TypeElement> identifiers = new HashMap<>();

  /**
   * The compiler's utilities for elements, set when the compiler starts the
   * processor.
   */
  @NonFinal
  Elements elements;

  /**
   * Whether the module's index is written.
   */
  @NonFinal
  boolean written;

  /**
   * Creates the processor, as javac does when it finds it on the processor
   * path.
   */
  public RuleProcessor() {
  }

  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  @Override
  public synchronized void init(ProcessingEnvironment environment) {
    super.init(environment);
    elements = environment.getElementUtils();
  }

  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    if (round.processingOver()) {
      return false;
    }
    Map<Registration.Entry, TypeElement> listed = new LinkedHashMap<>();
    nested(round.getRootElements()).forEach(element -> {
      Ruling ruling = Ruling.of(Type.of(element, elements));
      ruling.check().forEach(reason -> error(element, "%s", reason.message()));
      try {
        ruling.declared(Map.of(), Registration.Entry.class).forEach(entry -> listed.put(entry, element));
      } catch (IOException exception) {
        error(element, "%s can't be read: %s", element.getQualifiedName(), exception.getMessage());
      }
    });
    if (listed.isEmpty()) {
      return false;
    }
    if (written) {
      listed.values().forEach(type -> error(type, """
          %s is registered after this module's index was written; a registered type cannot be generated.""",
          type.getQualifiedName()));
      return false;
    }
    listed.forEach((entry, type) -> {
      TypeElement other = identifiers.putIfAbsent(entry.identity(), type);
      if (other != null) {
        error(type, "%s and %s are both registered as %s.", other.getQualifiedName(), type.getQualifiedName(),
            entry.identity());
      }
    });
    write(listed);
    written = true;
    return false;
  }

  /**
   * Lists the types among some elements, and every type nested in them.
   *
   * @param elements elements, such as a round's root elements
   * @return the types, each before those nested in it
   */
  private static Stream<TypeElement> nested(Collection<? extends Element> elements) {
    return ElementFilter.typesIn(elements).stream()
        .flatMap(type -> Stream.concat(Stream.of(type), nested(type.getEnclosedElements())));
  }

  /**
   * Writes the module's index: the SDK's version, then each entry's binary
   * name, in the order of their canonical names.
   *
   * @param listed the entries, each with the type declaring it
   */
  private void write(Map<Registration.Entry, TypeElement> listed) {
    Element[] originating = listed.values().toArray(Element[]::new);
    try (Writer writer = processingEnv.getFiler()
        .createResource(StandardLocation.CLASS_OUTPUT, "", Registration.INDEX, originating)
        .openWriter()) {
      writer.write(Stream.concat(Stream.of(version()), listed.keySet().stream()
          .sorted(Comparator.comparing(Registration.Entry::qualified))
          .map(Registration.Entry::binary))
          .collect(Collectors.joining("\n", "", "\n")));
    } catch (IOException exception) {
      error(listed.values().iterator().next(), "Could not write %s: %s", Registration.INDEX, exception.getMessage());
    }
  }

  /**
   * Reads the SDK's version, which the index begins with.
   *
   * @return the version
   * @throws IOException when it is missing or empty
   */
  private static String version() throws IOException {
    try (InputStream stream = RuleProcessor.class.getResourceAsStream(VERSION)) {
      if (stream == null) {
        throw new IOException(String.format("The SDK's %s is missing.", VERSION));
      }
      String version = new String(stream.readAllBytes(), StandardCharsets.UTF_8).strip();
      if (version.isEmpty()) {
        throw new IOException(String.format("The SDK's version in %s is empty.", VERSION));
      }
      return version;
    }
  }

  /**
   * Reports an error on an element, failing the compilation.
   *
   * @param element   the element the error is about
   * @param format    message format, as {@link String#format} takes it
   * @param arguments message arguments
   */
  private void error(@NonNull Element element, @NonNull String format, @NonNull Object... arguments) {
    processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, String.format(format, arguments), element);
  }
}
