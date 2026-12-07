package cat.tabbie.sdk.registry.processor;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registration;
import cat.tabbie.sdk.target.Version;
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
 * content {@link Artifact family}; {@link Registered}'s rules check what
 * each may be, and this checks no two of a module's distributions or Collar
 * kinds share an identifier, in the form {@link Identity} parses. A
 * {@link Catalog} names a type that reads and orders versions: a
 * {@link Version} of itself, with a public constructor taking a version's id.
 * Every type is listed together in the first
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
    ElementFilter.typesIn(round.getElementsAnnotatedWith(Catalog.class)).forEach(this::checkCatalog);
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
    registered.forEach(this::checkRegistered);
    write(listed);
    written = true;
  }

  /**
   * Checks no two of the module's distributions or Collar kinds share an
   * identifier. What each registered type may be is {@link Registered}'s
   * rules' to check, so a type they refuse is skipped here.
   *
   * @param type the registered type
   */
  private void checkRegistered(TypeElement type) {
    if (kind(type).filter(kind -> kind != Artifact.class).isEmpty() || !type.getKind().isInterface()) {
      return;
    }
    try {
      String parsed = Identity.parse(type.getAnnotation(Registered.class).value()).canonical();
      if (distributions.putIfAbsent(parsed, type) != null) {
        error(type, "%s and %s are both registered as %s.", distributions.get(parsed).getQualifiedName(),
            type.getQualifiedName(), parsed);
      }
    } catch (IllegalArgumentException exception) {
      // Registered.NamesIdentifier refuses it
    }
  }

  /**
   * Checks the type a {@code @Catalog} names can read and order versions: a
   * {@link Version} of itself, with a public constructor taking a version's
   * id. The registry checks the same when it loads, with the same message.
   *
   * @param type the type carrying {@code @Catalog}
   */
  private void checkCatalog(TypeElement type) {
    TypeElement version = elements.getTypeElement(Version.class.getCanonicalName());
    TypeElement string = elements.getTypeElement(String.class.getCanonicalName());
    type.getAnnotationMirrors().stream()
        .filter(mirror -> ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName()
            .contentEquals(Catalog.class.getCanonicalName()))
        .flatMap(mirror -> mirror.getElementValues().values().stream())
        .map(value -> (TypeMirror) value.getValue())
        .findFirst()
        .ifPresent(line -> {
          boolean ordered = types.directSupertypes(line).stream()
              .filter(DeclaredType.class::isInstance)
              .map(DeclaredType.class::cast)
              .anyMatch(each -> each.asElement().equals(version) && each.getTypeArguments().size() == 1
                  && types.isSameType(each.getTypeArguments().getFirst(), line));
          boolean reads = ElementFilter.constructorsIn(types.asElement(line).getEnclosedElements()).stream()
              .anyMatch(constructor -> constructor.getModifiers().contains(Modifier.PUBLIC)
                  && constructor.getParameters().size() == 1
                  && types.isSameType(constructor.getParameters().getFirst().asType(), string.asType()));
          if (!ordered || !reads) {
            error(type, "%s", Catalog.NamesOrderedVersion.refuse(new Compiled.Model(elements).type(type).display(),
                types.asElement(line).getSimpleName().toString()).message());
          }
        });
  }

  /**
   * Finds the kind a type is a type of: the first of {@link Distribution},
   * {@link Collar} and {@link Artifact} it extends.
   *
   * @param type the type
   * @return the kind, or empty when it extends none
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
   *
   * @param listed the types the module lists, in order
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
   *
   * @return the version
   * @throws IOException when the version can't be read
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
