package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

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
 * {@code META-INF} is never encapsulated.
 *
 * @param sdk   version of the SDK the module was compiled against, such as
 *              {@code 0.1.0}, so core can refuse a module built for another
 * @param types the types the module registers: each distribution and content
 *              family, in a fixed order
 */
public record Registration(@NonNull String sdk, @NonNull List<Class<?>> types) {

  /**
   * Where a module's index lies: a resource holding the SDK's version on its
   * first line, then the binary name of each type listed, one per line.
   */
  public static final String INDEX = "META-INF/tabbie/registration";

  /**
   * Where a module's statements lie: a properties resource holding each
   * guard's Javadoc description, by its type's binary name, a {@code #} and
   * its name, which the processor writes beside the index, since Javadoc
   * doesn't reach run time.
   */
  public static final String STATEMENTS = "META-INF/tabbie/statements";

  /**
   * The statements read from each module, or each class loader for the class
   * path, as they are first asked for.
   */
  private static final Map<Object, Map<String, String>> STATED =
      Collections.synchronizedMap(new WeakHashMap<>());

  /**
   * Copies the types, and checks the version is given.
   *
   * @throws IllegalArgumentException when the version is blank
   */
  public Registration {
    types = List.copyOf(types);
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
          : Optional.of(read(index, name -> Optional.ofNullable(Class.forName(module, name))));
    }
  }

  /**
   * Reads every index a class loader finds, loading each type listed through
   * the loader: those of the modules it defines, and those on its class
   * path.
   *
   * @param loader class loader to read through
   * @return registrations, in the order the loader finds their indexes
   * @throws IOException when an index cannot be read, or names no version
   * @throws Violation   with {@link Reason.Registry.Unreachable} when an
   *                     index lists a type the loader cannot load
   */
  public static List<Registration> of(@NonNull ClassLoader loader) throws IOException {
    List<Registration> registrations = new ArrayList<>();
    for (URL found : Collections.list(loader.getResources(INDEX))) {
      try (InputStream index = found.openStream()) {
        registrations.add(read(index, name -> load(name, loader)));
      }
    }
    return registrations;
  }

  /**
   * Finds a guard's statement, its Javadoc's description, in the statements
   * of the module declaring it, or of the class path for a type on it.
   *
   * @param type   the type declaring the guard
   * @param method the guard's name
   * @return the statement, or empty when the module states none for it
   * @throws Violation with {@link Reason.Registry.Unreachable} when the
   *                   statements cannot be read
   */
  public static Optional<String> statement(@NonNull Class<?> type, @NonNull String method) {
    Module module = type.getModule();
    ClassLoader loader = type.getClassLoader();
    Object source = module.isNamed() || loader == null ? module : loader;
    Map<String, String> stated = STATED.computeIfAbsent(source, _ -> stated(module, loader));
    return Optional.ofNullable(stated.get(String.format("%s#%s", type.getName(), method)));
  }

  /**
   * Reads a module's statements, or every statements resource a class loader
   * finds for the class path.
   *
   * @param module the module, or an unnamed one for the class path
   * @param loader the class loader finding the class path's resources, or null
   *               to read the module's own
   * @return each guard's description, by its type's binary name and its name
   */
  private static Map<String, String> stated(Module module, ClassLoader loader) {
    Properties read = new Properties();
    try {
      if (module.isNamed() || loader == null) {
        try (InputStream statements = module.getResourceAsStream(STATEMENTS)) {
          if (statements != null) {
            read.load(new InputStreamReader(statements, StandardCharsets.UTF_8));
          }
        }
      } else {
        for (URL found : Collections.list(loader.getResources(STATEMENTS))) {
          try (InputStream statements = found.openStream()) {
            read.load(new InputStreamReader(statements, StandardCharsets.UTF_8));
          }
        }
      }
    } catch (IOException exception) {
      throw new Violation(new Reason.Registry.Unreachable(STATEMENTS), exception);
    }
    return Map.copyOf(read.stringPropertyNames().stream()
        .collect(Collectors.toMap(key -> key, read::getProperty)));
  }

  /**
   * Reads one index, finding each type it lists by its binary name.
   *
   * @param index   the index, as written
   * @param finding how a type is found by its binary name
   * @return the registration
   * @throws IOException when the index can't be read
   */
  private static Registration read(InputStream index, Function<String, Optional<Class<?>>> finding)
      throws IOException {
    List<String> lines = new String(index.readAllBytes(), StandardCharsets.UTF_8).lines()
        .map(String::strip)
        .filter(line -> !line.isEmpty())
        .toList();
    if (lines.isEmpty()) {
      throw new IOException(String.format("A registration index, %s, begins with the SDK's version.", INDEX));
    }
    return new Registration(lines.getFirst(), lines.subList(1, lines.size()).stream()
        .<Class<?>>map(name -> finding.apply(name)
            .orElseThrow(() -> new Violation(new Reason.Registry.Unreachable(name))))
        .toList());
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
}
