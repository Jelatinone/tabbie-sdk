package cat.tabbie.sdk.registry.processor;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.distribution.Start;
import cat.tabbie.sdk.distribution.Stop;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registration;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

/**
 * Writes a module's {@link Registration} index, at
 * {@link Registration#INDEX}: the SDK's version, then the binary name of every
 * type the module registers, one per line. Core reads it from each module it
 * loads, so the module declares nothing for it.
 *
 * <p>
 * A registered type is a {@link Distribution}, a {@link Collar} kind or a
 * content {@link Artifact family}. A distribution or a Collar kind is an
 * interface, never instantiated, and names its identifier, in the form
 * {@link Identity} parses, unique within the module, and a family names
 * none. A
 * {@link Catalog} is a static method of a distribution, taking nothing and
 * returning {@code List<Version>}. Every type is listed together in the first
 * round with anything to list, so a type another processor generates cannot
 * be registered.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class RegistrationProcessor extends Processor {

  /**
   * Where the SDK's processors find the SDK's version, written into it when
   * the SDK is built.
   */
  static String VERSION = "/META-INF/tabbie/sdk.version";

  /**
   * Registered distributions, by the identifier each names.
   */
  Map<String, TypeElement> distributions = new HashMap<>();

  /**
   * Whether the module's index is written.
   */
  @NonFinal
  boolean written;

  /**
   * Creates the processor, as javac does when it finds it on the processor
   * path. It reads registrations and catalogs.
   */
  public RegistrationProcessor() {
    super(Set.of(Registered.class.getCanonicalName(), Catalog.class.getCanonicalName()));
  }

  @Override
  protected void round(RoundEnvironment round) {
    ElementFilter.methodsIn(round.getElementsAnnotatedWith(Catalog.class)).forEach(this::catalog);
    Set<TypeElement> registered = ElementFilter.typesIn(round.getElementsAnnotatedWith(Registered.class));
    List<TypeElement> listed = registered.stream()
        .sorted(Comparator.comparing(type -> type.getQualifiedName().toString()))
        .toList();
    if (listed.isEmpty()) {
      return;
    }
    if (written) {
      listed.forEach(type -> error(type, """
          %s is registered after this module's index was written; a registered type cannot be generated.""",
          type.getQualifiedName()));
      return;
    }
    registered.forEach(this::check);
    write(listed);
    state(round);
    written = true;
  }

  /**
   * Checks a registered type is what its kind lets it be: a distribution or a
   * Collar kind is an interface naming its identifier, and a family names
   * none.
   */
  private void check(TypeElement type) {
    String id = type.getAnnotation(Registered.class).value();
    Optional<Class<?>> kind = kind(type);
    if (kind.isEmpty()) {
      error(type, """
          %s is registered, but is neither a distribution, a Collar kind nor a content family: extend \
          Distribution, Collar or Artifact.""", type.getQualifiedName());
      return;
    }
    if (kind.get() == Artifact.class) {
      if (!id.isEmpty()) {
        error(type, "%s registers itself, so it names no identifier; only a distribution or a Collar kind does.",
            type.getQualifiedName());
      }
      return;
    }
    String noun = kind.get() == Distribution.class ? "distribution" : "Collar kind";
    if (type.getKind() != ElementKind.INTERFACE) {
      error(type, "%s is a %s, so it is an interface, never instantiated.", type.getQualifiedName(), noun);
      return;
    }
    try {
      String parsed = Identity.parse(id).canonical();
      if (distributions.putIfAbsent(parsed, type) != null) {
        error(type, "%s and %s are both registered as %s.", distributions.get(parsed).getQualifiedName(),
            type.getQualifiedName(), parsed);
      }
    } catch (IllegalArgumentException exception) {
      error(type, """
          %s is a %s, so it names its identifier, such as @Registered("%s"), rather than "%s".""",
          type.getQualifiedName(), noun, kind.get() == Distribution.class ? "minecraft-java:paper"
              : "minecraft-java:world", id);
    }
  }

  /**
   * Checks a catalog is a static method of a distribution, taking nothing and
   * returning {@code List<Version>}.
   */
  private void catalog(ExecutableElement method) {
    TypeElement owner = (TypeElement) method.getEnclosingElement();
    String name = String.format("%s.%s", owner.getQualifiedName(), method.getSimpleName());
    if (kind(owner).filter(Distribution.class::equals).isEmpty()) {
      error(method, "%s is a @Catalog, so it is declared on a distribution, a type extending Distribution.", name);
    } else if (!method.getModifiers().contains(Modifier.STATIC) || !method.getParameters().isEmpty()) {
      error(method, "%s is a @Catalog, so it is static and takes nothing.", name);
    } else if (method.getReturnType().getKind() != TypeKind.DECLARED
        || !method.getReturnType().toString().equals("java.util.List<cat.tabbie.sdk.target.Version>")) {
      error(method, "%s is a @Catalog, so it returns List<Version>, rather than %s.", name,
          method.getReturnType());
    }
  }

  /**
   * Finds the kind a type is a type of: the first of {@link Distribution},
   * {@link Collar} and {@link Artifact} it extends.
   */
  private Optional<Class<?>> kind(TypeElement type) {
    return Stream.<Class<?>>of(Distribution.class, Collar.class, Artifact.class)
        .filter(kind -> !type.getQualifiedName().contentEquals(kind.getCanonicalName()))
        .filter(kind -> Optional.ofNullable(elements.getTypeElement(kind.getCanonicalName()))
            .filter(element -> types.isAssignable(types.erasure(type.asType()), types.erasure(element.asType())))
            .isPresent())
        .findFirst();
  }

  /**
   * Writes the module's index: the SDK's version, then each listed type's
   * binary name.
   */
  private void write(List<TypeElement> listed) {
    Element[] originating = listed.toArray(Element[]::new);
    try (Writer writer = processingEnv.getFiler()
        .createResource(StandardLocation.CLASS_OUTPUT, "", Registration.INDEX, originating)
        .openWriter()) {
      writer.write(Stream.concat(Stream.of(version()), listed.stream()
          .map(type -> elements.getBinaryName(type).toString()))
          .collect(Collectors.joining("\n", "", "\n")));
    } catch (IOException exception) {
      error(listed.getFirst(), "Could not write %s: %s", Registration.INDEX, exception.getMessage());
    }
  }

  /**
   * Writes the module's statements, at {@link Registration#STATEMENTS}: each
   * guard's Javadoc description, by its type's binary name, a {@code #} and
   * its name, so the registry reads at run time what Javadoc says. A module
   * with no guard writes none.
   */
  private void state(RoundEnvironment round) {
    SortedMap<String, String> statements = new TreeMap<>();
    nested(round.getRootElements()).forEach(type -> ElementFilter.methodsIn(type.getEnclosedElements()).stream()
        .filter(method -> method.getReturnType().getKind() == TypeKind.BOOLEAN)
        .map(method -> new Compiled.Defined(method, elements, types))
        .filter(method -> method.has(Start.Before.class.getCanonicalName())
            || method.has(Start.After.class.getCanonicalName()) || method.has(Stop.After.class.getCanonicalName()))
        .forEach(method -> method.statement().ifPresent(statement -> statements.put(String.format("%s#%s",
            elements.getBinaryName(type), method.name()), statement))));
    if (statements.isEmpty()) {
      return;
    }
    StringBuilder text = new StringBuilder();
    statements.forEach((key, statement) -> {
      java.util.Properties single = new java.util.Properties();
      single.setProperty(key, statement);
      StringWriter stored = new StringWriter();
      try {
        single.store(stored, null);
      } catch (IOException exception) {
        throw new UncheckedIOException(exception);
      }
      stored.toString().lines()
          .filter(line -> !line.startsWith("#"))
          .forEach(line -> text.append(line).append('\n'));
    });
    try (Writer writer = processingEnv.getFiler()
        .createResource(StandardLocation.CLASS_OUTPUT, "", Registration.STATEMENTS)
        .openWriter()) {
      writer.write(text.toString());
    } catch (IOException exception) {
      processingEnv.getMessager().printMessage(javax.tools.Diagnostic.Kind.ERROR, String.format(
          "Could not write %s: %s", Registration.STATEMENTS, exception.getMessage()));
    }
  }

  /**
   * Reads the version of the SDK these processors belong to.
   */
  private static String version() throws IOException {
    try (InputStream stream = RegistrationProcessor.class.getResourceAsStream(VERSION)) {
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
}
