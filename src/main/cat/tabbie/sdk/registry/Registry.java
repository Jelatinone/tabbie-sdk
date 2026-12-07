package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Addon;
import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Product;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Compatibility;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Target;
import cat.tabbie.sdk.target.Version;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * Everything tabbie knows of, read from every {@link Registration}: the
 * distributions each loaded module registers, by identifier and with the
 * versions each reads, its content families, and every registered type's
 * declarations and the records they keep. A registry is read once, when core
 * loads its modules, and never changes.
 *
 * <p>
 * A registered type is a type of the kind it extends: a {@link Distribution}
 * or a {@link Collar} kind, each named by its identifier, or a content
 * {@link Artifact family}. A
 * distribution goes by its identifier and by that of every registered type it
 * extends, as {@link Applies} names them. Its environments are those of the
 * nearest type-level {@code @Applies} up what it extends that names any, and
 * its versions are read by the line the nearest {@link Catalog} names.
 *
 * <p>
 * Each registered type, and every type nested in it, is read as a
 * {@link Declaration} and checked by the SDK's {@link Rule rules}, as the
 * processor checks it while the module compiles. The processor writes the
 * index a module is found by, so every module met them once; they run again
 * because the SDK a module runs against may not be the one it compiled
 * against. The shapes say where each family's content goes, so the registry
 * answers which families {@link #supports(Identity, Environment, Class)
 * install} where, and {@link #check(Product.Build) checks} a release has a
 * shape taking what it holds.
 *
 * <p>
 * A module is read whole or not at all. One whose index can't be read, whose
 * types break a rule, or that claims a type, an identifier or a record's key
 * another module claims too, is {@link #refused() refused} with every reason,
 * every claimant of a name alike, and the others load without it. Leaving one
 * out can leave another naming a distribution no loaded module registers,
 * which refuses that one too, until none is.
 *
 * @param registrations registrations, in the order they were found, those
 *                      refused left out
 * @param distributions every registered distribution type, the types others
 *                      extend included, by identifier
 * @param collars       every registered Collar kind, by identifier
 * @param lines         the line each distribution type declaring a
 *                      {@link Catalog} names, by that type
 * @param families      every registered content family
 * @param declarations  every registered type and every type nested in it,
 *                      as read, by type
 * @param records       every record Tabbie keeps, by its key
 * @param refused       each module refused, by its origin, with every reason
 *                      it was refused for
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Map<Identity<Distribution>, Class<? extends Distribution>> distributions,
    @NonNull Map<Identity<Collar>, Class<? extends Collar>> collars,
    @NonNull Map<Class<?>, Class<? extends Version<?>>> lines,
    @NonNull Set<Class<? extends Artifact>> families,
    @NonNull Map<Class<?>, Declaration> declarations,
    @NonNull Map<String, Declaration> records,
    @NonNull Map<String, List<Reason>> refused) {

  /**
   * The kinds a registered type is a type of.
   */
  private static final List<Class<?>> KINDS = List.of(Distribution.class, Collar.class, Artifact.class);

  /**
   * Copies the registrations, the distributions, the Collar kinds, the
   * lines, the families, the declarations, the records and the refusals.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    distributions = Map.copyOf(distributions);
    collars = Map.copyOf(collars);
    lines = Map.copyOf(lines);
    families = Set.copyOf(families);
    declarations = Map.copyOf(declarations);
    records = Map.copyOf(records);
    refused = Map.copyOf(refused);
  }

  /**
   * Reads registrations into a registry: what each listed type is, from its
   * {@link Registered} annotation and the kind it is a type of, every
   * distribution's line, and every registered type's declarations. A module
   * that can't be read is refused, and the rest are read without it.
   *
   * @param registrations registrations, in the order they were found
   * @return the registry, with the modules it refused and why
   */
  public static Registry of(@NonNull List<Registration> registrations) {
    return of(registrations, Map.of());
  }

  /**
   * Reads registrations into a registry, refusing more modules until every
   * one left reads.
   *
   * @param registrations the registrations left to read
   * @param refused       the modules refused so far, by origin
   * @return the registry
   */
  private static Registry of(List<Registration> registrations, Map<String, List<Reason>> refused) {
    Reading reading = new Reading();
    registrations.forEach(reading::read);
    Map<String, List<Reason>> settled = reading.settle();
    Map<String, List<Reason>> found = settled;
    if (settled.isEmpty()) {
      Registry registry = reading.registry(registrations, refused);
      found = reading.judge(registry);
      if (found.isEmpty()) {
        return registry;
      }
    }
    Map<String, List<Reason>> more = new LinkedHashMap<>(refused);
    more.putAll(found);
    return of(registrations.stream().filter(each -> !more.containsKey(each.origin())).toList(), more);
  }

  /**
   * Loads every registration the SDK's class loader finds: those of the
   * modules and the class path beside the SDK, which registers nothing
   * itself.
   *
   * @return the registry, with the modules it refused and why
   * @throws IOException when the loader can't list the indexes
   */
  public static Registry load() throws IOException {
    return load(Registry.class.getClassLoader());
  }

  /**
   * Loads every registration a class loader finds: those of the modules it
   * defines, and those on its class path, each index on its own, so one that
   * can't be read refuses only its module.
   *
   * @param loader class loader to read through
   * @return the registry, with the modules it refused and why
   * @throws IOException when the loader can't list the indexes
   */
  public static Registry load(@NonNull ClassLoader loader) throws IOException {
    List<Registration> registrations = new ArrayList<>();
    Map<String, List<Reason>> refused = new LinkedHashMap<>();
    for (URL found : Collections.list(loader.getResources(Registration.INDEX))) {
      try {
        registrations.add(Registration.of(found, loader));
      } catch (IOException exception) {
        refused.put(found.toString(), List.of(new Reason.Registry.Unreachable(found.toString())));
      } catch (Violation violation) {
        refused.put(found.toString(), List.of(violation.reason()));
      }
    }
    return of(registrations, refused);
  }

  /**
   * Loads every registration in a module layer and the layers it builds on,
   * as core does for the extensions it loads into layers of their own: the
   * layer's modules first, then each layer beneath, each module by name
   * within its layer. A module whose index can't be read is refused alone.
   *
   * @param layer layer to load from
   * @return the registry, with the modules it refused and why
   */
  public static Registry load(@NonNull ModuleLayer layer) {
    Set<ModuleLayer> layers = new LinkedHashSet<>();
    Deque<ModuleLayer> pending = new ArrayDeque<>(List.of(layer));
    while (!pending.isEmpty()) {
      ModuleLayer next = pending.removeFirst();
      if (layers.add(next)) {
        pending.addAll(next.parents());
      }
    }
    List<Registration> registrations = new ArrayList<>();
    Map<String, List<Reason>> refused = new LinkedHashMap<>();
    for (ModuleLayer loaded : layers) {
      for (Module module : loaded.modules().stream().sorted(Comparator.comparing(Module::getName)).toList()) {
        try {
          Registration.of(module).ifPresent(registrations::add);
        } catch (IOException exception) {
          refused.put(module.getName(), List.of(new Reason.Registry.Unreachable(module.getName())));
        } catch (Violation violation) {
          refused.put(module.getName(), List.of(violation.reason()));
        }
      }
    }
    return of(registrations, refused);
  }

  /**
   * Finds a registered distribution's type.
   *
   * @param id the distribution's identifier
   * @return its type, or empty when none is registered by it
   */
  public Optional<Class<? extends Distribution>> type(@NonNull Identity<Distribution> id) {
    return Optional.ofNullable(distributions.get(id));
  }

  /**
   * Finds the identifier a distribution type is registered by.
   *
   * @param type a distribution type
   * @return its identifier, or empty when it is not registered
   */
  public Optional<Identity<Distribution>> id(@NonNull Class<?> type) {
    return distributions.entrySet().stream()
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
        .map(type -> levels(type).stream()
            .flatMap(List::stream)
            .map(this::id)
            .flatMap(Optional::stream)
            .map(Identity::canonical)
            .collect(Collectors.toUnmodifiableSet()))
        .orElse(Set.of());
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
   * Returns the line a distribution's versions are read in.
   *
   * @param id the distribution's identifier
   * @return its line's version type, empty when it reads none
   */
  public Optional<Class<? extends Version<?>>> line(@NonNull Identity<Distribution> id) {
    return catalogued(id).map(lines::get);
  }

  /**
   * Reads a version of a distribution in its line. Any id the line reads is
   * a version, listed anywhere or not.
   *
   * @param id      the distribution's identifier
   * @param version the version's id
   * @return the version, or empty when the distribution reads no line
   * @throws IllegalArgumentException when the line can't read the id, saying
   *                                  why
   */
  public Optional<Version<?>> version(@NonNull Identity<Distribution> id, @NonNull String version) {
    return line(id).map(line -> Version.read(line, version));
  }

  /**
   * Whether a family's content installs on a distribution in an environment:
   * whether one of its {@link cat.tabbie.sdk.moment.Install @Install} shapes,
   * or the family itself, applies there, by the {@code @Applies} written on
   * it and on each type it is nested in.
   *
   * @param distribution the distribution's identifier
   * @param environment  the environment
   * @param family       the family, a type of it, or a family it is a type of
   * @return true when an install shape of the family applies there
   */
  public boolean supports(
      @NonNull Identity<Distribution> distribution,
      @NonNull Environment environment,
      @NonNull Class<?> family) {
    Set<String> names = names(distribution);
    return declarations.entrySet().stream()
        .filter(entry -> Layout.of(entry.getValue().type()).installed())
        .filter(entry -> owner(entry.getKey())
            .filter(owner -> owner.isAssignableFrom(family) || family.isAssignableFrom(owner))
            .filter(Artifact.class::isAssignableFrom)
            .isPresent())
        .anyMatch(entry -> Applies.Region.read(entry.getKey()).stream()
            .anyMatch(region -> region.appliesTo(names) && region.appliesTo(environment)));
  }

  /**
   * Finds the outfit a distribution wears on one side: the one declared in
   * the distribution, or else in the nearest distribution it extends, that
   * applies to the environment.
   *
   * @param distribution the distribution's identifier
   * @param environment  the side
   * @return the outfit, or empty when the distribution and every distribution
   *         it extends declare none for that side
   */
  public Optional<Declaration> outfit(
      @NonNull Identity<Distribution> distribution,
      @NonNull Environment environment) {
    return type(distribution).stream()
        .flatMap(type -> levels(type).stream().flatMap(List::stream))
        .flatMap(each -> Stream.of(each.getDeclaredClasses())
            .filter(Coat.Outfit.class::isAssignableFrom)
            .sorted(Comparator.comparing(Class::getSimpleName)))
        .filter(outfit -> {
          Applies applies = outfit.getAnnotation(Applies.class);
          return applies == null || applies.environments().length == 0
              || List.of(applies.environments()).contains(environment);
        })
        .flatMap(outfit -> Optional.ofNullable(declarations.get(outfit)).stream())
        .findFirst();
  }

  /**
   * Assesses an artifact on a target: unsupported where its family installs
   * nowhere on the target's distribution and environment, and otherwise
   * supported where it names the target.
   *
   * @param artifact the artifact
   * @param target   the target
   * @return the assessment
   */
  public Compatibility compatibility(@NonNull Artifact artifact, @NonNull Target target) {
    if (!supports(target.distribution(), target.environment(), artifact.getClass())) {
      return Compatibility.UNSUPPORTED;
    }
    return artifact.targets().stream().anyMatch(candidate -> candidate.match(target))
        ? Compatibility.SUPPORTED
        : Compatibility.UNKNOWN;
  }

  /**
   * Assesses an add-on's build on a target: unsupported where any of its
   * artifacts is, supported where every artifact is and the build names the
   * target, and otherwise unknown.
   *
   * @param build  the add-on's build
   * @param target the target
   * @return the assessment
   */
  public Compatibility compatibility(@NonNull Addon.Build build, @NonNull Target target) {
    Set<Compatibility> assessments = build.content().stream()
        .map(artifact -> compatibility(artifact, target))
        .collect(Collectors.toSet());
    if (assessments.contains(Compatibility.UNSUPPORTED)) {
      return Compatibility.UNSUPPORTED;
    }
    return build.targets().stream().anyMatch(candidate -> candidate.match(target))
        && assessments.stream().allMatch(result -> result == Compatibility.SUPPORTED)
            ? Compatibility.SUPPORTED
            : Compatibility.UNKNOWN;
  }

  /**
   * Checks a release has somewhere to go: an
   * {@link cat.tabbie.sdk.moment.Install @Install} shape of its distribution,
   * or of a distribution it extends, applying to the release's environment
   * and to the version of one of its targets.
   *
   * @param build release to check
   * @throws Violation with {@link Reason.Registry.Incomplete} when no such
   *                   shape takes what the release holds
   */
  public void check(@NonNull Product.Build build) {
    Set<String> names = names(build.distribution());
    boolean installed = declarations.entrySet().stream()
        .filter(entry -> Layout.of(entry.getValue().type()).installed())
        .filter(entry -> owner(entry.getKey())
            .flatMap(this::id)
            .filter(owner -> names.contains(owner.canonical()))
            .isPresent())
        .anyMatch(entry -> Applies.Region.read(entry.getKey()).stream()
            .anyMatch(region -> region.appliesTo(names) && region.appliesTo(build.environment())
                && build.targets().stream().anyMatch(candidate -> region.bounds().appliesTo(candidate.version()))));
    if (!installed) {
      throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(),
          build.content().iterator().next().getClass().getName()));
    }
  }

  /**
   * Finds the family or distribution a type belongs to: itself, or the
   * nearest type it is written in, that the registry registered.
   *
   * @param type the type
   * @return the owner, or empty when the registry registered none
   */
  private Optional<Class<?>> owner(Class<?> type) {
    return Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getEnclosingClass)
        .filter(each -> families.contains(each) || id(each).isPresent())
        .findFirst();
  }

  /**
   * Finds the kind a type is a type of: the first of the kinds it extends.
   *
   * @param type the type
   * @return the kind, or empty when it extends none
   */
  private static Optional<Class<?>> kind(Class<?> type) {
    return KINDS.stream()
        .filter(kind -> kind != type && kind.isAssignableFrom(type))
        .findFirst();
  }

  /**
   * Finds the nearest type up what a distribution extends, itself first, that
   * carries a {@link Catalog}.
   *
   * @param type the distribution's type
   * @return the type carrying it, or empty when none does
   * @throws Violation with {@link Reason.Registry.Duplicate} when two are
   *                   equally near
   */
  private static Optional<Class<?>> catalogued(Class<?> type) {
    return nearest(type, declarer -> declarer.isAnnotationPresent(Catalog.class));
  }

  /**
   * Finds the nearest type up a type's ancestry, itself first, that a test
   * holds for, nearer meaning fewer steps up what it extends.
   *
   * @param type the type
   * @param test the test
   * @return the nearest type it holds for, or empty when none
   * @throws Violation with {@link Reason.Registry.Duplicate} when two types at
   *                   the nearest distance hold it
   */
  private static Optional<Class<?>> nearest(Class<?> type, Predicate<Class<?>> test) {
    for (List<Class<?>> level : levels(type)) {
      List<Class<?>> holding = level.stream().filter(test).toList();
      if (holding.size() > 1) {
        throw new Violation(new Reason.Registry.Duplicate(String.format("%s, equally near %s",
            holding.stream().map(Class::getName).sorted().collect(Collectors.joining(" and ")), type.getName())));
      }
      if (holding.size() == 1) {
        return Optional.of(holding.getFirst());
      }
    }
    return Optional.empty();
  }

  /**
   * Lists a distribution's ancestry a level at a time: itself, then the
   * distributions it extends directly, then the ones those extend, each once,
   * at the nearest level it is reached.
   *
   * @param type the distribution
   * @return the levels, nearest first, each in the order its types are
   *         declared
   */
  private static List<List<Class<?>>> levels(Class<?> type) {
    List<List<Class<?>>> levels = new ArrayList<>();
    Set<Class<?>> seen = new HashSet<>();
    List<Class<?>> level = List.of(type);
    while (!level.isEmpty()) {
      levels.add(level);
      seen.addAll(level);
      level = level.stream()
          .flatMap(each -> Arrays.stream(each.getInterfaces()))
          .filter(Distribution.class::isAssignableFrom)
          .filter(parent -> !seen.contains(parent))
          .distinct()
          .toList();
    }
    return levels;
  }

  /**
   * One reading of registrations: what each type registers and declares,
   * gathered as the types are read, then settled together, with every
   * refusal kept by the module it refuses rather than thrown.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  private static final class Reading {

    Map<Class<?>, Set<Class<?>>> types = new LinkedHashMap<>();

    Map<Identity<Distribution>, Class<? extends Distribution>> distributions = new LinkedHashMap<>();

    Map<Identity<Collar>, Class<? extends Collar>> collars = new LinkedHashMap<>();

    Map<Class<?>, Declaration> declarations = new LinkedHashMap<>();

    Map<Class<?>, String> origins = new HashMap<>();

    Map<Class<?>, Class<? extends Version<?>>> lines = new LinkedHashMap<>();

    Map<String, Declaration> records = new LinkedHashMap<>();

    Map<String, List<String>> claimedTypes = new LinkedHashMap<>();

    Map<String, List<String>> claimedIdentifiers = new LinkedHashMap<>();

    Map<String, List<String>> claimedKeys = new LinkedHashMap<>();

    Map<String, List<Reason>> refused = new LinkedHashMap<>();

    /**
     * Reads one module's listed types: each one's declaration and those of
     * the types nested in it, then its registration, if the rules let it.
     *
     * @param registration the module's registration
     */
    void read(Registration registration) {
      for (Class<?> type : registration.types()) {
        if (declare(type, registration.origin())) {
          Optional.ofNullable(type.getAnnotation(Registered.class)).ifPresent(registered -> register(type,
              registered.value(), registration.origin()));
        }
      }
    }

    /**
     * Settles what was read together: each distribution's line and each
     * record's key, and every name claimed twice, which refuses each module
     * claiming it.
     *
     * @return the modules refused, by origin, empty when none is
     */
    Map<String, List<Reason>> settle() {
      for (Class<? extends Distribution> type : distributions.values()) {
        try {
          catalogued(type).ifPresent(declarer -> lines.computeIfAbsent(declarer,
              each -> each.getAnnotation(Catalog.class).value()));
        } catch (Violation violation) {
          refuse(origins.get(type), violation.reason());
        }
      }
      declarations.forEach((type, declaration) -> {
        Metatabbie.Retained retained = Metatabbie.Retained.of(declaration.type());
        if (!retained.shared()) {
          retained.key().ifPresent(key -> {
            records.putIfAbsent(key, declaration);
            claim(claimedKeys, key, origins.get(type));
          });
        }
      });
      Stream.of(claimedTypes, claimedIdentifiers, claimedKeys).forEach(claims -> claims.forEach((name, claiming) -> {
        if (claiming.size() > 1) {
          claiming.stream().distinct().forEach(origin -> refuse(origin, new Reason.Registry.Duplicate(name)));
        }
      }));
      return refused;
    }

    /**
     * Makes the registry of what was read, once it is settled with nothing
     * refused.
     *
     * @param registrations the registrations read
     * @param refused       the modules refused before
     * @return the registry
     */
    Registry registry(List<Registration> registrations, Map<String, List<Reason>> refused) {
      Set<Class<? extends Artifact>> families = types.getOrDefault(Artifact.class, Set.of()).stream()
          .<Class<? extends Artifact>>map(family -> family.asSubclass(Artifact.class))
          .collect(Collectors.toCollection(LinkedHashSet::new));
      return new Registry(registrations, distributions, collars, lines, families, declarations, records, refused);
    }

    /**
     * Judges every declaration by the rules that need the registry, the
     * loaded class and the registry itself in hand.
     *
     * @param registry the registry of what was read
     * @return the modules refused, by origin, empty when none is
     */
    Map<String, List<Reason>> judge(Registry registry) {
      declarations.forEach((type, declaration) -> {
        try {
          Rule.loadAll(type, declaration, registry).forEach(reason -> refuse(origins.get(type), reason));
        } catch (Violation violation) {
          refuse(origins.get(type), violation.reason());
        }
      });
      return refused;
    }

    /**
     * Registers one type as a type of its kind, and a distribution or a Collar
     * kind by its identifier too, claiming each name for its module. The type
     * has passed {@link Registered}'s rules, so it is of a kind and, unless a
     * family, an interface naming its identifier.
     *
     * @param type   the registered type
     * @param id     the identifier its {@code @Registered} names
     * @param origin the module registering it
     */
    private void register(Class<?> type, String id, String origin) {
      Class<?> kind = kind(type).orElseThrow();
      claim(claimedTypes, type.getName(), origin);
      types.computeIfAbsent(kind, _ -> new LinkedHashSet<>()).add(type);
      if (kind == Artifact.class) {
        return;
      }
      claim(claimedIdentifiers, Identity.parse(id).toString(), origin);
      if (kind == Distribution.class) {
        distributions.putIfAbsent(Identity.parse(id), type.asSubclass(Distribution.class));
      } else {
        collars.putIfAbsent(Identity.parse(id), type.asSubclass(Collar.class));
      }
    }

    /**
     * Reads a type, and every type nested in it, as declarations, checking
     * each by the SDK's rules, and refusing its module for each refusal.
     *
     * @param type   the type
     * @param origin the module it is read from
     * @return true when the type itself breaks no rule
     */
    private boolean declare(Class<?> type, String origin) {
      if (declarations.containsKey(type)) {
        return true;
      }
      Declaration declaration = new Declaration(new Loaded(type));
      List<Reason.Declaration> found = Rule.checkAll(declaration);
      found.forEach(reason -> refuse(origin, reason));
      declarations.put(type, declaration);
      origins.put(type, origin);
      for (Class<?> nested : type.getDeclaredClasses()) {
        declare(nested, origin);
      }
      return found.isEmpty();
    }

    /**
     * Claims a name for a module: a type, an identifier or a record's key,
     * each among the names of its sort.
     *
     * @param claims the names of its sort claimed so far, by the modules
     *               claiming each
     * @param name   the name
     * @param origin the module claiming it
     */
    private static void claim(Map<String, List<String>> claims, String name, String origin) {
      claims.computeIfAbsent(name, _ -> new ArrayList<>()).add(origin);
    }

    /**
     * Refuses a module for a reason, beside any it was refused for already.
     *
     * @param origin the module
     * @param reason why
     */
    private void refuse(String origin, Reason reason) {
      refused.computeIfAbsent(origin, _ -> new ArrayList<>()).add(reason);
    }
  }
}
