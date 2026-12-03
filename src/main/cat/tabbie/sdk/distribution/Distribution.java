package cat.tabbie.sdk.distribution;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.meta.attribute.Conditions;
import cat.tabbie.sdk.meta.registry.Registrable;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Platform;
import cat.tabbie.sdk.target.Target;
import cat.tabbie.sdk.target.Version;
import lombok.NonNull;

/**
 * A runtime family, such as the vanilla game, a mod loader or a plugin server,
 * declared as an interface that is never instantiated. It is the root of a
 * Cat: the {@link cat.tabbie.sdk.shape.Shaped shapes} nested in it are paths
 * from the Cat's folder, and its build goes where its
 * {@link cat.tabbie.sdk.moment.Install @Install} shape says. What content it
 * supports follows from each content family's install shapes, which the
 * {@link cat.tabbie.sdk.registry.Registry registry} reads. Version resolution,
 * installation conflicts, filesystem observations and deployment belong to
 * core.
 *
 * <p>
 * Every interface extending this one that a module
 * {@link Registered registers} is a distribution, named by its {@link Identity}:
 * Fabric is {@code minecraft-java:fabric}. What a distribution extends is what
 * it is related to, so the base every distribution of a game extends, such as
 * {@code minecraft-java:base}, names all of them at once wherever
 * {@link Applies} names distributions. Any module can add distributions of its
 * own, and a {@link Registry} lists every registered one.
 *
 * <p>
 * A distribution's environments are those of the nearest type-level
 * {@link Applies#environments()} up what it extends, or every environment when
 * none says. Its versions are those of the nearest {@link Catalog} up what it
 * extends.
 */
@Registrable(Registrable.As.TYPES)
public interface Distribution {

  /**
   * Every registered distribution, by identifier, with the versions each
   * reads. It is read once, when core loads its modules, and never changes.
   *
   * @param types    every registered distribution type, the types others
   *                 extend included, by identifier
   * @param catalogs the versions of every type declaring a {@link Catalog},
   *                 in release order, by that type
   */
  record Registry(
      @NonNull Map<Identity<Distribution>, Class<? extends Distribution>> types,
      @NonNull Map<Class<?>, List<Version>> catalogs) {

    /**
     * Copies the types and the catalogs.
     */
    public Registry {
      types = Map.copyOf(types);
      catalogs = Map.copyOf(catalogs);
    }

    /**
     * Reads the distributions' catalogs into a registry: every
     * {@link Catalog} on a type the distributions extend, once each.
     *
     * @param types every registered distribution type, by identifier
     * @return the registry
     * @throws Violation with {@link Reason.Registry.Duplicate} when two
     *                   catalogs are equally near a distribution, or one lists
     *                   an identifier twice, and with
     *                   {@link Reason.Registry.Unreachable} when a catalog
     *                   cannot be called
     */
    public static Registry of(@NonNull Map<Identity<Distribution>, Class<? extends Distribution>> types) {
      Map<Class<?>, List<Version>> catalogs = new LinkedHashMap<>();
      for (Class<? extends Distribution> type : types.values()) {
        catalogued(type).ifPresent(declarer -> catalogs.computeIfAbsent(declarer, Registry::read));
      }
      return new Registry(types, catalogs);
    }

    /**
     * Finds a registered distribution's type.
     *
     * @param id the distribution's identifier
     * @return its type, or empty when none is registered by it
     */
    public Optional<Class<? extends Distribution>> type(@NonNull Identity<Distribution> id) {
      return Optional.ofNullable(types.get(id));
    }

    /**
     * Finds the identifier a distribution type is registered by.
     *
     * @param type a distribution type
     * @return its identifier, or empty when it is not registered
     */
    public Optional<Identity<Distribution>> id(@NonNull Class<?> type) {
      return types.entrySet().stream()
          .filter(entry -> entry.getValue().equals(type))
          .map(Map.Entry::getKey)
          .findFirst();
    }

    /**
     * Returns every name a distribution goes by: its identifier and the
     * identifier of every registered type it extends, as the text
     * {@link Applies} names them by.
     *
     * @param id the distribution's identifier
     * @return its names, empty when none is registered by it
     */
    public Set<String> names(@NonNull Identity<Distribution> id) {
      return type(id)
          .map(type -> ancestry(type).stream()
              .map(this::id)
              .flatMap(Optional::stream)
              .map(Identity::canonical)
              .collect(Collectors.toUnmodifiableSet()))
          .orElse(Set.of());
    }

    /**
     * Returns every distribution's names, as {@link #names(Identity<Distribution>)} gives them.
     *
     * @return the names of each registered distribution
     */
    public Set<Set<String>> names() {
      return types.keySet().stream()
          .map(this::names)
          .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns the environments a distribution runs in: those of the nearest
     * type-level {@link Applies} up what it extends that names any, or every
     * environment.
     *
     * @param id the distribution's identifier
     * @return its environments, empty when none is registered by it
     */
    public Set<Environment> environments(@NonNull Identity<Distribution> id) {
      return type(id)
          .map(type -> nearest(type, declarer -> Stream.of(declarer.getDeclaredAnnotationsByType(Applies.class))
              .anyMatch(applies -> applies.environments().length > 0))
              .<Set<Environment>>map(declarer -> Stream.of(declarer.getDeclaredAnnotationsByType(Applies.class))
                  .flatMap(applies -> Stream.of(applies.environments()))
                  .collect(Collectors.toCollection(() -> EnumSet.noneOf(Environment.class))))
              .orElseGet(() -> EnumSet.allOf(Environment.class)))
          .map(Set::copyOf)
          .orElse(Set.of());
    }

    /**
     * Finds the type whose {@link Catalog} a distribution reads: the nearest
     * declaring one up what it extends.
     *
     * @param id the distribution's identifier
     * @return the declaring type, or empty when the distribution reads none or
     *         none is registered by it
     */
    public Optional<Class<?>> catalogued(@NonNull Identity<Distribution> id) {
      return type(id).flatMap(Registry::catalogued);
    }

    /**
     * Returns a distribution's versions, in release order.
     *
     * @param id the distribution's identifier
     * @return its catalog's versions, empty when it reads none
     */
    public List<Version> catalog(@NonNull Identity<Distribution> id) {
      return catalogued(id).map(catalogs::get).orElse(List.of());
    }

    /**
     * Finds one of a distribution's versions.
     *
     * @param id      the distribution's identifier
     * @param version the version's identifier
     * @return the version, or empty when the distribution's catalog lists none
     *         by that identifier
     */
    public Optional<Version> version(@NonNull Identity<Distribution> id, @NonNull String version) {
      return catalog(id).stream()
          .filter(candidate -> candidate.id().equals(version))
          .findFirst();
    }

    /**
     * Describes a selected target as choosing reads it: every name of its
     * distribution, its environment, the platform it runs on and its version.
     * Choosing retires in pass 6.1.
     *
     * @param target   the selected target
     * @param platform the platform the target runs on
     * @return the target as conditions match it
     */
    public Conditions.Target target(@NonNull Target target, @NonNull Platform platform) {
      return new Conditions.Target(names(target.distribution()), target.environment(), platform, target.version());
    }

    /**
     * Finds the nearest type up what a distribution extends that declares a
     * {@link Catalog}.
     *
     * @throws Violation with {@link Reason.Registry.Duplicate} when two are
     *                   equally near
     */
    private static Optional<Class<?>> catalogued(Class<?> type) {
      return nearest(type, declarer -> Stream.of(declarer.getDeclaredMethods())
          .anyMatch(method -> method.isAnnotationPresent(Catalog.class)));
    }

    /**
     * Calls the one {@link Catalog} a type declares and checks what it
     * returns.
     */
    private static List<Version> read(Class<?> declarer) {
      List<Method> declared = Stream.of(declarer.getDeclaredMethods())
          .filter(method -> method.isAnnotationPresent(Catalog.class))
          .toList();
      if (declared.size() != 1) {
        throw new Violation(new Reason.Registry.Duplicate(String.format("@Catalog in %s", declarer.getName())));
      }
      Method method = declared.getFirst();
      if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 0) {
        throw new Violation(new Reason.Registry.Unreachable(String.format("%s.%s", declarer.getName(),
            method.getName())));
      }
      List<Version> versions;
      try {
        versions = ((List<?>) method.invoke(null)).stream()
            .map(Version.class::cast)
            .toList();
      } catch (InvocationTargetException exception) {
        throw new Violation(new Reason.Registry.Unreachable(String.format("%s.%s", declarer.getName(),
            method.getName())), exception.getCause());
      } catch (IllegalAccessException | ClassCastException exception) {
        throw new Violation(new Reason.Registry.Unreachable(String.format("%s.%s", declarer.getName(),
            method.getName())), exception);
      }
      Set<String> seen = new HashSet<>();
      versions.stream()
          .map(Version::id)
          .filter(id -> !seen.add(id))
          .findFirst()
          .ifPresent(id -> {
            throw new Violation(new Reason.Registry.Duplicate(String.format("%s in %s's catalog", id,
                declarer.getName())));
          });
      return versions;
    }

    /**
     * Finds the nearest type up a type's ancestry, itself first, that a test
     * holds for, nearer meaning fewer steps up what it extends.
     *
     * @throws Violation with {@link Reason.Registry.Duplicate} when two types
     *                   at the nearest distance hold it
     */
    private static Optional<Class<?>> nearest(Class<?> type, Predicate<Class<?>> test) {
      List<Class<?>> level = List.of(type);
      Set<Class<?>> seen = new HashSet<>();
      while (!level.isEmpty()) {
        List<Class<?>> holding = level.stream().filter(test).distinct().toList();
        if (holding.size() > 1) {
          throw new Violation(new Reason.Registry.Duplicate(String.format("%s, equally near %s",
              holding.stream().map(Class::getName).sorted().collect(Collectors.joining(" and ")), type.getName())));
        }
        if (holding.size() == 1) {
          return Optional.of(holding.getFirst());
        }
        seen.addAll(level);
        level = level.stream()
            .flatMap(each -> Arrays.stream(each.getInterfaces()))
            .filter(Distribution.class::isAssignableFrom)
            .filter(parent -> !seen.contains(parent))
            .distinct()
            .toList();
      }
      return Optional.empty();
    }

    /**
     * Lists a type and every type it extends that is a distribution, nearest
     * first.
     */
    private static List<Class<?>> ancestry(Class<?> type) {
      Set<Class<?>> found = new LinkedHashSet<>();
      Deque<Class<?>> pending = new ArrayDeque<>(List.of(type));
      while (!pending.isEmpty()) {
        Class<?> next = pending.removeFirst();
        if (Distribution.class.isAssignableFrom(next) && found.add(next)) {
          pending.addAll(Arrays.asList(next.getInterfaces()));
        }
      }
      return new ArrayList<>(found);
    }
  }
}
