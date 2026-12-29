package cat.tabbie.sdk.consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Member;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.net.URISyntaxException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.registry.Registry;

/**
 * What a module compiling against the SDK sees: every exported public type,
 * whose public signatures may name only what a module can reach too. A public
 * method returning a package-private type, or a type in a package the SDK
 * doesn't export, compiles inside the SDK and fails in every module.
 */
class ConsumerContractsTest {

  // Packages a module reaches beside the SDK's exported ones: the JDK's, and Jackson's, which the SDK requires
  // transitively
  private static final List<String> REACHED = List.of("java.", "javax.", "tools.jackson.");

  @Test
  void exportedTypes_nameOnlyReachableTypes_inEveryPublicSignature() throws IOException, URISyntaxException {
    Path location = Path.of(Registry.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    List<Class<?>> checked;
    List<String> unreachable;
    try (FileSystem jar = Files.isDirectory(location) ? null : FileSystems.newFileSystem(location)) {
      Path classes = jar == null ? location : jar.getPath("/");
      Set<String> exported = exported(classes);

      checked = types(classes, exported).stream().filter(ConsumerContractsTest::visible).toList();
      unreachable = checked.stream()
          .flatMap(type -> unreachable(type, exported))
          .distinct()
          .sorted()
          .toList();
    }

    assertTrue(checked.contains(Registry.class), "The SDK's exported types were found to check");
    assertEquals(List.of(), unreachable, "Public signatures name types a module can't reach");
  }

  // A public type leaking one a module can't see, which the walk above must catch
  public static final class Leaking {

    public Hidden hidden() {
      return new Hidden();
    }
  }

  static final class Hidden {
  }

  @Test
  void unreachable_findsAHiddenTypeInAPublicSignature() {
    List<String> found = unreachable(Leaking.class, Set.of(Leaking.class.getPackageName())).toList();

    assertEquals(List.of(String.format("%s.hidden names %s", Leaking.class.getName(), Hidden.class.getName())),
        found);
  }

  // The packages the SDK exports to every module
  private static Set<String> exported(Path classes) throws IOException {
    try (InputStream descriptor = Files.newInputStream(classes.resolve("module-info.class"))) {
      return ModuleDescriptor.read(descriptor).exports().stream()
          .filter(exports -> !exports.isQualified())
          .map(ModuleDescriptor.Exports::source)
          .collect(Collectors.toSet());
    }
  }

  // Every type compiled into an exported package
  private static List<Class<?>> types(Path classes, Set<String> exported) throws IOException {
    try (Stream<Path> files = Files.walk(classes)) {
      return files
          .filter(file -> file.toString().endsWith(".class"))
          .map(file -> classes.relativize(file).toString().replace('\\', '.').replace('/', '.'))
          .map(name -> name.substring(0, name.length() - ".class".length()))
          .filter(name -> !name.endsWith("module-info") && !name.endsWith("package-info"))
          .filter(name -> name.lastIndexOf('.') > 0 && exported.contains(name.substring(0, name.lastIndexOf('.'))))
          .map(ConsumerContractsTest::load)
          .toList();
    }
  }

  private static Class<?> load(String name) {
    try {
      return Class.forName(name, false, ConsumerContractsTest.class.getClassLoader());
    } catch (ClassNotFoundException exception) {
      throw new IllegalStateException(String.format("%s was compiled but can't be loaded.", name), exception);
    }
  }

  // Whether a module sees a type: public, and every type around it public too
  private static boolean visible(Class<?> type) {
    if (type.isAnonymousClass() || type.isLocalClass() || type.isSynthetic()) {
      return false;
    }
    for (Class<?> around = type; around != null; around = around.getEnclosingClass()) {
      if (!Modifier.isPublic(around.getModifiers())) {
        return false;
      }
    }
    return true;
  }

  // Each type a visible type's public signatures name that a module can't reach, as "where names what"
  private static Stream<String> unreachable(Class<?> type, Set<String> exported) {
    Stream<java.util.Map.Entry<String, java.lang.reflect.Type>> named = Stream.of(
        Stream.concat(Optional.ofNullable(type.getGenericSuperclass()).stream(),
            Arrays.stream(type.getGenericInterfaces()))
            .map(supertype -> java.util.Map.entry(type.getName(), supertype)),
        Arrays.stream(type.getDeclaredFields())
            .filter(ConsumerContractsTest::exposed)
            .map(field -> java.util.Map.entry(where(type, field), field.getGenericType())),
        Stream.concat(Arrays.stream(type.getDeclaredMethods()), Arrays.stream(type.getDeclaredConstructors()))
            .filter(ConsumerContractsTest::exposed)
            .flatMap(executable -> Stream.of(
                Stream.of(executable instanceof java.lang.reflect.Method method
                    ? method.getGenericReturnType()
                    : void.class),
                Arrays.stream(executable.getGenericParameterTypes()),
                Arrays.stream(executable.getGenericExceptionTypes()))
                .flatMap(each -> each)
                .map(each -> java.util.Map.entry(where(type, executable), each))))
        .flatMap(each -> each);
    return named.flatMap(entry -> classes(entry.getValue())
        .filter(named_ -> !reachable(named_, exported))
        .map(named_ -> String.format("%s names %s", entry.getKey(), named_.getName())));
  }

  // Whether a member is part of what a module sees
  private static boolean exposed(Member member) {
    return !member.isSynthetic()
        && (Modifier.isPublic(member.getModifiers()) || Modifier.isProtected(member.getModifiers()))
        && !(member instanceof java.lang.reflect.Method method && method.isBridge());
  }

  private static String where(Class<?> type, Field field) {
    return String.format("%s.%s", type.getName(), field.getName());
  }

  private static String where(Class<?> type, Executable executable) {
    return String.format("%s.%s", type.getName(), executable.getName());
  }

  // Every class a generic type names: itself, its arguments and bounds, and an array's component
  private static Stream<Class<?>> classes(java.lang.reflect.Type type) {
    return switch (type) {
      case Class<?> clazz when clazz.isArray() -> classes(clazz.getComponentType());
      case Class<?> clazz -> Stream.of(clazz);
      case ParameterizedType parameterized -> Stream.concat(classes(parameterized.getRawType()),
          Arrays.stream(parameterized.getActualTypeArguments()).flatMap(ConsumerContractsTest::classes));
      case WildcardType wildcard -> Stream.concat(Arrays.stream(wildcard.getUpperBounds()),
          Arrays.stream(wildcard.getLowerBounds())).flatMap(ConsumerContractsTest::classes);
      case GenericArrayType array -> classes(array.getGenericComponentType());
      case TypeVariable<?> _ -> Stream.empty();
      default -> Stream.empty();
    };
  }

  // Whether a module reaches a class: a primitive, or visible and in a package it reaches
  private static boolean reachable(Class<?> type, Set<String> exported) {
    if (type.isPrimitive()) {
      return true;
    }
    String name = type.getPackageName();
    return visible(type) && (exported.contains(name) || REACHED.stream().anyMatch(name::startsWith));
  }
}
