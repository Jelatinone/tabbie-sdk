package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import lombok.NonNull;

/**
 * What one module adds to tabbie: the types it registers. While a module
 * compiles, its processor writes them to the module's {@link #INDEX index},
 * after the version of the SDK it compiled against, and core reads every
 * module's index into a {@link Registry}, which learns what each type is from
 * its annotations, and reads every type nested in it. A module declares
 * nothing for core to find it: the index is a resource, and a resource under
 * {@code META-INF} is never encapsulated. The processor writes the index, so
 * a module compiled without it registers nothing.
 *
 * @param origin where it was read from: the module's name, or where its
 *               index lies on the class path
 * @param sdk    version of the SDK the module was compiled against, such as
 *               {@code 0.1.0}, so core can refuse a module built for another
 * @param types  the types the module registers: each distribution and
 *               content family, in a fixed order
 */
public record Registration(@NonNull String origin, @NonNull String sdk, @NonNull List<Class<?>> types) {

  /**
   * Where a module's index lies: a resource holding the SDK's version on its
   * first line, then the binary name of each type listed, one per line.
   */
  public static final String INDEX = "META-INF/tabbie/registration";

  /**
   * Copies the types, and checks the origin and the version are given.
   *
   * @throws IllegalArgumentException when the origin or the version is blank
   */
  public Registration {
    types = List.copyOf(types);
    if (origin.isBlank()) {
      throw new IllegalArgumentException("A registration names where it was read from.");
    }
    if (sdk.isBlank()) {
      throw new IllegalArgumentException("A registration names the SDK version its module compiled against.");
    }
  }

  /**
   * Reads a named module's index, loading each type it lists from the module.
   *
   * @param module module to read
   * @return its registration, or empty for a module without an index
   * @throws IOException when the index cannot be read, or names no version
   * @throws Violation   with {@link Reason.Registry.Unreachable} when the
   *                     index lists a type the module does not hold
   */
  public static Optional<Registration> of(@NonNull Module module) throws IOException {
    try (InputStream index = module.getResourceAsStream(INDEX)) {
      return index == null
          ? Optional.empty()
          : Optional.of(read(module.getName(), index, name -> Optional.ofNullable(Class.forName(module, name))));
    }
  }

  /**
   * Reads one index a class loader found, loading each type it lists through
   * the loader.
   *
   * @param found  where the index lies, as the loader found it
   * @param loader class loader to load each type through
   * @return the registration, from its module's name, or from where the
   *         index lies for types on the class path
   * @throws IOException when the index cannot be read, or names no version
   * @throws Violation   with {@link Reason.Registry.Unreachable} when the
   *                     index lists a type the loader cannot load
   */
  public static Registration of(@NonNull URL found, @NonNull ClassLoader loader) throws IOException {
    try (InputStream index = found.openStream()) {
      return read(found.toString(), index, name -> load(name, loader));
    }
  }

  /**
   * Reads one index, finding each type it lists by its binary name. Its
   * origin is the name of the module its types are in, or, for types on the
   * class path, where the index lies.
   *
   * @param found   where the index lies
   * @param index   the index, as written
   * @param finding how a type is found by its binary name
   * @return the registration
   * @throws IOException when the index can't be read
   */
  private static Registration read(String found, InputStream index, Function<String, Optional<Class<?>>> finding)
      throws IOException {
    List<String> lines = new String(index.readAllBytes(), StandardCharsets.UTF_8).lines()
        .map(String::strip)
        .filter(line -> !line.isEmpty())
        .toList();
    if (lines.isEmpty()) {
      throw new IOException(String.format("A registration index, %s, begins with the SDK's version.", INDEX));
    }
    List<Class<?>> types = lines.subList(1, lines.size()).stream()
        .<Class<?>>map(name -> finding.apply(name)
            .orElseThrow(() -> new Violation(new Reason.Registry.Unreachable(name))))
        .toList();
    String origin = types.stream()
        .map(Class::getModule)
        .filter(Module::isNamed)
        .map(Module::getName)
        .findFirst()
        .orElse(found);
    return new Registration(origin, lines.getFirst(), types);
  }

  /**
   * Loads a type through a class loader, without initializing it.
   *
   * @param name   the type's binary name
   * @param loader the class loader
   * @return the type, or empty when the loader can't find it
   */
  private static Optional<Class<?>> load(String name, ClassLoader loader) {
    try {
      return Optional.of(Class.forName(name, false, loader));
    } catch (ClassNotFoundException exception) {
      return Optional.empty();
    }
  }

  /**
   * One type a module's index lists, declared by the rule listing it, such as
   * each registered type.
   *
   * @param binary    the type's binary name, the line the index lists it by
   * @param qualified the type's canonical name, which orders the index
   * @param identity  the identifier it is registered by, canonical, which no
   *                  other entry of the module may share
   */
  public record Entry(@NonNull String binary, @NonNull String qualified, @NonNull String identity) {
  }
}
