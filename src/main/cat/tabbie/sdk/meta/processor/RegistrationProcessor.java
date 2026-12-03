package cat.tabbie.sdk.meta.processor;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.meta.registry.Registered;
import cat.tabbie.sdk.meta.registry.Registrable;
import cat.tabbie.sdk.meta.registry.Registration;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

/**
 * Writes a module's {@link Registration} index, at
 * {@link Registration#INDEX}: the SDK's version, then the binary name of every
 * type the module registers and every type declaring a contribution, one per
 * line. Core reads it from each module it loads, so the module declares
 * nothing for it.
 *
 * <p>
 * A registered type is a type of a {@link Registrable registrable kind}. A
 * distribution is an interface, never instantiated, and names its identifier, in the form {@link Identity}
 * parses, unique within the module, and a type of any other kind names none.
 * A {@link Catalog} is a static method of a distribution, taking nothing and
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
   * path. A type declaring a contribution may carry no registration, so it
   * reads every annotation.
   */
  public RegistrationProcessor() {
    super(Set.of("*"));
  }

  @Override
  protected void round(RoundEnvironment round) {
    ElementFilter.methodsIn(round.getElementsAnnotatedWith(Catalog.class)).forEach(this::catalog);
    Set<TypeElement> registered = ElementFilter.typesIn(round.getElementsAnnotatedWith(Registered.class));
    List<TypeElement> listed = Stream.concat(registered.stream(), nested(round.getRootElements())
        .filter(type -> ElementFilter.methodsIn(type.getEnclosedElements()).stream()
            .anyMatch(method -> !actions(method).isEmpty())))
        .distinct()
        .sorted(Comparator.comparing(type -> type.getQualifiedName().toString()))
        .toList();
    if (listed.isEmpty()) {
      return;
    }
    if (written) {
      listed.forEach(type -> error(type, """
          %s is listed after this module's index was written; a registered type or a contribution cannot be \
          generated.""", type.getQualifiedName()));
      return;
    }
    registered.forEach(this::check);
    write(listed);
    written = true;
  }

  /**
   * Checks a registered type is what its registrable kind lets it be: a
   * distribution names its identifier, and any other type names none.
   */
  private void check(TypeElement type) {
    String id = type.getAnnotation(Registered.class).value();
    if (mirror(type, Registrable.class).isPresent()) {
      error(type, "%s is a registrable kind, so its own types are registered rather than it.",
          type.getQualifiedName());
      return;
    }
    Optional<TypeElement> kind = kind(type);
    if (kind.isEmpty()) {
      error(type, "%s is registered, but is a type of no registrable kind, a type marked @Registrable.",
          type.getQualifiedName());
      return;
    }
    if (!kind.get().getQualifiedName().contentEquals(Distribution.class.getCanonicalName())) {
      if (!id.isEmpty()) {
        error(type, "%s registers itself, so it names no identifier; only a distribution does.",
            type.getQualifiedName());
      }
      return;
    }
    if (type.getKind() != ElementKind.INTERFACE) {
      error(type, "%s is a distribution, so it is an interface, never instantiated.", type.getQualifiedName());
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
          %s is a distribution, so it names its identifier, such as @Registered("minecraft-java:paper"), rather \
          than "%s".""", type.getQualifiedName(), id);
    }
  }

  /**
   * Checks a catalog is a static method of a distribution, taking nothing and
   * returning {@code List<Version>}.
   */
  private void catalog(ExecutableElement method) {
    TypeElement owner = (TypeElement) method.getEnclosingElement();
    String name = String.format("%s.%s", owner.getQualifiedName(), method.getSimpleName());
    if (kind(owner).filter(found -> found.getQualifiedName()
        .contentEquals(Distribution.class.getCanonicalName())).isEmpty()) {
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
   * Finds the registrable kind a type is a type of: the nearest of its
   * supertypes marked {@link Registrable}.
   */
  private Optional<TypeElement> kind(TypeElement type) {
    Deque<TypeMirror> pending = new ArrayDeque<>(types.directSupertypes(type.asType()));
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      TypeMirror next = pending.removeFirst();
      if (!(types.asElement(next) instanceof TypeElement element)
          || !seen.add(element.getQualifiedName().toString())) {
        continue;
      }
      if (element.getAnnotation(Registrable.class) != null) {
        return Optional.of(element);
      }
      pending.addAll(types.directSupertypes(next));
    }
    return Optional.empty();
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
