package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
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
import cat.tabbie.sdk.metatabbie.Collar;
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
 * {@link Declaration} and checked by the SDK's {@link Rules}, as the processor
 * checks it while the module compiles, so a module compiled without the
 * processor meets the same rules. The shapes say where each family's content
 * goes, so the registry answers which families
 * {@link #supports(Identity, Environment, Class) install} where, and
 * {@link #check(Product.Build) checks} a release has a shape taking what it
 * holds.
 *
 * @param registrations registrations, in the order they were found
 * @param distributions every registered distribution type, the types others
 *                      extend included, by identifier
 * @param collars       every registered Collar kind, by identifier
 * @param lines         the line each distribution type declaring a
 *                      {@link Catalog} names, by that type
 * @param families      every registered content family
 * @param declarations  every registered type and every type nested in it,
 *                      as read, by type
 * @param records       every record Tabbie keeps, by its key
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Map<Identity<Distribution>, Class<? extends Distribution>> distributions,
    @NonNull Map<Identity<Collar>, Class<? extends Collar>> collars,
    @NonNull Map<Class<?>, Class<? extends Version<?>>> lines,
    @NonNull Set<Class<? extends Artifact>> families,
    @NonNull Map<Class<?>, Declaration> declarations,
    @NonNull Map<String, Declaration> records) {

  /**
   * The kinds a registered type is a type of.
   */
  private static final List<Class<?>> KINDS = List.of(Distribution.class, Collar.class, Artifact.class);

  /**
   * Copies the registrations, the distributions, the Collar kinds, the
   * lines, the families, the declarations and the records.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    distributions = Map.copyOf(distributions);
    collars = Map.copyOf(collars);
    lines = Map.copyOf(lines);
    families = Set.copyOf(families);
    declarations = Map.copyOf(declarations);
    records = Map.copyOf(records);
  }

  /**
   * Reads registrations into a registry: what each listed type is, from its
   * {@link Registered} annotation and the kind it is a type of, every
   * distribution's line, and every registered type's declarations.
   *
   * @param registrations registrations, in the order they were found
   * @return the registry
   * @throws Violation with a {@link Reason.Declaration} when a type the
   *                   registry reads breaks one of the SDK's {@link Rules},
   *                   or names in {@code @Applies(to)} a distribution no
   *                   module registers, or a parameter's default lies
   *                   outside its bounds, or a {@code @Catalog} names a type
   *                   that can't read and order versions, or a bound is one
   *                   its line can't read, or bounds run backwards; with
   *                   {@link Reason.Registry.Duplicate} when a type is
   *                   registered twice, two distributions share an
   *                   identifier, two catalogs are equally near a
   *                   distribution, or two records share a key; with
   *                   {@link Reason.Registry.Unregistered} when a registered
   *                   type is of neither kind, a distribution is not an
   *                   interface, or its identifier is not one; with
   *                   {@link Reason.Registry.Unreachable} when a parameter's
   *                   default cannot be called; and with
   *                   {@link Reason.Registry.Unaligned} when a region bounds
   *                   versions in a line a distribution it names doesn't
   *                   read
   */
  public static Registry of(@NonNull List<Registration> registrations) {
    Reading reading = new Reading();
    registrations.forEach(registration -> registration.types().forEach(reading::read));
    return reading.registry(registrations);
  }

  /**
   * Loads every registration the SDK's class loader finds: those of the
   * modules and the class path beside the SDK, which registers nothing
   * itself.
   *
   * @return the registry
   * @throws IOException when an index cannot be read
   * @throws Violation   as {@link Registration#of(ClassLoader)} and
   *                     {@link #of(List)} do
   */
  public static Registry load() throws IOException {
    return of(Registration.of(Registry.class.getClassLoader()));
  }

  /**
   * Loads every registration in a module layer and the layers it builds on,
   * as core does for the extensions it loads into layers of their own: the
   * layer's modules first, then each layer beneath, each module by name
   * within its layer.
   *
   * @param layer layer to load from
   * @return the registry
   * @throws IOException when an index cannot be read
   * @throws Violation   as {@link Registration#of(Module)} and
   *                     {@link #of(List)} do
   */
  public static Registry load(@NonNull ModuleLayer layer) throws IOException {
    Set<ModuleLayer> layers = new LinkedHashSet<>();
    Deque<ModuleLayer> pending = new ArrayDeque<>(List.of(layer));
    while (!pending.isEmpty()) {
      ModuleLayer next = pending.removeFirst();
      if (layers.add(next)) {
        pending.addAll(next.parents());
      }
    }
    List<Registration> registrations = new ArrayList<>();
    for (ModuleLayer loaded : layers) {
      for (Module module : loaded.modules().stream().sorted(Comparator.comparing(Module::getName)).toList()) {
        Registration.of(module).ifPresent(registrations::add);
      }
    }
    return of(registrations);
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
        .map(type -> ancestry(type).stream()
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
        .filter(entry -> entry.getValue().installed())
        .filter(entry -> owner(entry.getKey())
            .filter(owner -> owner.isAssignableFrom(family) || family.isAssignableFrom(owner))
            .filter(Artifact.class::isAssignableFrom)
            .isPresent())
        .anyMatch(entry -> regions(entry.getKey()).stream()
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
    Deque<Class<?>> pending = new ArrayDeque<>(type(distribution).stream().toList());
    Set<Class<?>> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Class<?> next = pending.removeFirst();
      if (!seen.add(next)) {
        continue;
      }
      Optional<Declaration> worn = Optional.ofNullable(declarations.get(next)).stream()
          .flatMap(declaration -> declaration.outfits().stream())
          .filter(outfit -> outfit.environments().isEmpty() || outfit.environments().contains(environment.name()))
          .findFirst();
      if (worn.isPresent()) {
        return worn;
      }
      supertypes(next).forEach(pending::addLast);
    }
    return Optional.empty();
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
        .filter(entry -> entry.getValue().installed())
        .filter(entry -> owner(entry.getKey())
            .flatMap(this::id)
            .filter(owner -> names.contains(owner.canonical()))
            .isPresent())
        .anyMatch(entry -> regions(entry.getKey()).stream()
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
   */
  private Optional<Class<?>> owner(Class<?> type) {
    return Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getEnclosingClass)
        .filter(each -> families.contains(each) || id(each).isPresent())
        .findFirst();
  }

  /**
   * Reads what the {@code @Applies} declarations a type or method is under say
   * together: its own, within those of each type it is written in, outwards.
   */
  private static Set<Applies.Region> regions(AnnotatedElement element) {
    Class<?> declaring = element instanceof Method method ? method.getDeclaringClass() : (Class<?>) element;
    List<List<Applies>> levels = new ArrayList<>(Stream.<Class<?>>iterate(declaring, Objects::nonNull,
        Class::getEnclosingClass)
        .map(each -> List.of(each.getAnnotationsByType(Applies.class)))
        .toList()
        .reversed());
    if (element instanceof Method method) {
      levels.add(List.of(method.getAnnotationsByType(Applies.class)));
    }
    return Applies.Region.of(levels);
  }

  /**
   * Finds the kind a type is a type of: the first of the kinds it extends.
   */
  private static Optional<Class<?>> kind(Class<?> type) {
    return KINDS.stream()
        .filter(kind -> kind != type && kind.isAssignableFrom(type))
        .findFirst();
  }

  /**
   * Lists a type's direct supertypes.
   */
  private static Stream<Class<?>> supertypes(Class<?> type) {
    return Stream.concat(Stream.ofNullable(type.getSuperclass()), Stream.of(type.getInterfaces()));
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
   * Finds the nearest {@link Catalog} on a declaration or a type around it,
   * which names the line its {@code @Applies} bounds are read in: a type's
   * own, then those of the types it is nested in, or for a method, its
   * type's.
   *
   * @param element the type or method
   * @return the line's version type, empty when none is named
   */
  private static Optional<Class<? extends Version<?>>> catalog(AnnotatedElement element) {
    Class<?> declaring = element instanceof Method method ? method.getDeclaringClass() : (Class<?>) element;
    return Stream.<Class<?>>iterate(declaring, Objects::nonNull, Class::getEnclosingClass)
        .map(each -> each.getAnnotation(Catalog.class))
        .filter(Objects::nonNull)
        .<Class<? extends Version<?>>>map(Catalog::value)
        .findFirst();
  }

  /**
   * Reads the line a type's {@link Catalog} names, checking it can read and
   * order versions: a {@link Version} of itself, with a public constructor
   * taking a version's id.
   *
   * @param declarer the type carrying {@code @Catalog}
   * @return the line's version type
   * @throws Violation with {@link Reason.Declaration.Unordered} when the type
   *                   named can't read and order versions
   */
  private static Class<? extends Version<?>> lineNamed(Class<?> declarer) {
    Class<? extends Version<?>> line = declarer.getAnnotation(Catalog.class).value();
    boolean ordered = Stream.of(line.getGenericInterfaces())
        .anyMatch(each -> each instanceof ParameterizedType parameterized && parameterized.getRawType() == Version.class
            && parameterized.getActualTypeArguments()[0] == line);
    boolean reads = Stream.of(line.getConstructors())
        .anyMatch(constructor -> List.of(constructor.getParameterTypes()).equals(List.of(String.class)));
    if (!ordered || !reads) {
      throw new Violation(new Reason.Declaration.Unordered(new Loaded(declarer).display(), line.getSimpleName()));
    }
    return line;
  }

  /**
   * Finds the nearest type up a type's ancestry, itself first, that a test
   * holds for, nearer meaning fewer steps up what it extends.
   *
   * @throws Violation with {@link Reason.Registry.Duplicate} when two types at
   *                   the nearest distance hold it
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

  /**
   * One reading of registrations: what each type registers and declares,
   * gathered as the types are read, then checked together.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  private static final class Reading {

    Map<Class<?>, Set<Class<?>>> types = new LinkedHashMap<>();

    Map<Identity<Distribution>, Class<? extends Distribution>> distributions = new LinkedHashMap<>();

    Map<Identity<Collar>, Class<? extends Collar>> collars = new LinkedHashMap<>();

    Map<Class<?>, Declaration> declarations = new LinkedHashMap<>();

    /**
     * Reads one listed type: its registration, and its declaration and those
     * of the types nested in it.
     */
    void read(Class<?> type) {
      Optional.ofNullable(type.getAnnotation(Registered.class)).ifPresent(registered -> register(type,
          registered.value()));
      declare(type);
    }

    /**
     * Checks what was read together, and makes the registry.
     */
    Registry registry(List<Registration> registrations) {
      Map<Class<?>, Class<? extends Version<?>>> lines = new LinkedHashMap<>();
      for (Class<? extends Distribution> type : distributions.values()) {
        catalogued(type).ifPresent(declarer -> lines.computeIfAbsent(declarer, Registry::lineNamed));
      }
      declarations.keySet().stream()
          .filter(type -> type.isAnnotationPresent(Catalog.class))
          .forEach(Registry::lineNamed);
      known();
      Set<Class<? extends Artifact>> families = types.getOrDefault(Artifact.class, Set.of()).stream()
          .<Class<? extends Artifact>>map(family -> family.asSubclass(Artifact.class))
          .collect(Collectors.toCollection(LinkedHashSet::new));
      Map<String, Declaration> records = new LinkedHashMap<>();
      declarations.values().stream().filter(declaration -> !declaration.shared()).forEach(declaration -> declaration
          .key().ifPresent(key -> {
            if (records.putIfAbsent(key, declaration) != null) {
              throw new Violation(new Reason.Registry.Duplicate(key));
            }
          }));
      Registry registry = new Registry(registrations, distributions, collars, lines, families, declarations,
          records);
      align(registry);
      ranged();
      declarations.forEach(this::bounded);
      return registry;
    }

    /**
     * Checks every default a type's parameters give lies within their bounds,
     * those it inherits and may override included, and a record's fields', by
     * calling each once, as the runner would for a Cat that sets none.
     */
    private void bounded(Class<?> type, Declaration declaration) {
      List<Declaration.Parameter> parameters = Stream.concat(declaration.parameters().stream(),
          declaration.inherited().stream()).toList();
      if (parameters.isEmpty() || !type.isInterface()) {
        return;
      }
      Object defaults = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
          (proxy, method, arguments) -> {
            if (method.isDefault()) {
              return InvocationHandler.invokeDefault(proxy, method, arguments);
            }
            throw new IllegalStateException(String.format("%s.%s gives no default.", type.getName(),
                method.getName()));
          });
      for (Declaration.Parameter parameter : parameters) {
        String name = String.format("%s.%s", declaration.type().display(), parameter.name());
        Object value;
        try {
          value = type.getMethod(parameter.name()).invoke(defaults);
        } catch (ReflectiveOperationException | RuntimeException exception) {
          throw new Violation(new Reason.Registry.Unreachable(name), exception);
        }
        within(name, parameter, value);
        if (value instanceof Record bundle) {
          Loaded read = new Loaded(bundle.getClass());
          List<Declaration.Component> fields = read.components();
          RecordComponent[] components = bundle.getClass().getRecordComponents();
          for (int index = 0; index < components.length; index++) {
            Declaration.Component field = fields.get(index);
            Optional<Declaration.Parameter> part = field.parameter()
                .map(written -> Declaration.Parameter.of(field.name(), field.type(), written));
            if (part.isEmpty()) {
              continue;
            }
            String within = String.format("%s.%s", read.display(), field.name());
            try {
              within(within, part.get(), components[index].getAccessor().invoke(bundle));
            } catch (ReflectiveOperationException exception) {
              throw new Violation(new Reason.Registry.Unreachable(within), exception);
            }
          }
        }
      }
    }

    /**
     * Refuses a number outside its parameter's bounds.
     */
    private static void within(String name, Declaration.Parameter parameter, Object value) {
      if (value instanceof Number number
          && (number.doubleValue() < parameter.min() || number.doubleValue() > parameter.max())) {
        throw new Violation(new Reason.Declaration.Outbound(name, String.valueOf(value), parameter.bounds()));
      }
    }

    /**
     * Registers one type as a type of its kind, and a distribution or a Collar
     * kind by its identifier too.
     */
    private void register(Class<?> type, String id) {
      Class<?> kind = kind(type).orElseThrow(() -> new Violation(new Reason.Registry.Unregistered(type.getName())));
      if (!types.computeIfAbsent(kind, _ -> new LinkedHashSet<>()).add(type)) {
        throw new Violation(new Reason.Registry.Duplicate(type.getName()));
      }
      if (kind == Artifact.class) {
        return;
      }
      String noun = kind == Distribution.class ? "distribution" : "Collar kind";
      if (!type.isInterface()) {
        throw new Violation(new Reason.Registry.Unregistered(String.format(
            "%s, a %s that is not an interface", type.getName(), noun)));
      }
      Identity<?> parsed;
      try {
        parsed = Identity.parse(id);
      } catch (IllegalArgumentException exception) {
        throw new Violation(new Reason.Registry.Unregistered(String.format("%s, registered as \"%s\"",
            type.getName(), id)));
      }
      boolean taken = kind == Distribution.class
          ? distributions.putIfAbsent(Identity.parse(id), type.asSubclass(Distribution.class)) != null
              || collars.containsKey(Identity.<Collar>parse(id))
          : collars.putIfAbsent(Identity.parse(id), type.asSubclass(Collar.class)) != null
              || distributions.containsKey(Identity.<Distribution>parse(id));
      if (taken) {
        throw new Violation(new Reason.Registry.Duplicate(parsed.toString()));
      }
    }

    /**
     * Reads a type, and every type nested in it, as declarations, checking
     * each by the SDK's rules.
     */
    private void declare(Class<?> type) {
      if (declarations.containsKey(type)) {
        return;
      }
      Declaration declaration = new Declaration(new Loaded(type));
      Rules.check(declaration).stream().findFirst().ifPresent(reason -> {
        throw new Violation(reason);
      });
      declarations.put(type, declaration);
      for (Class<?> nested : type.getDeclaredClasses()) {
        declare(nested);
      }
    }

    /**
     * Checks every {@code @Applies(to)} names a registered distribution: each
     * declaration's own, and each of its methods'.
     */
    private void known() {
      Predicate<String> unknown = name -> !name.equals(Applies.ANY)
          && !distributions.containsKey(Identity.<Distribution>parse(name));
      declarations.forEach((type, declaration) -> Stream.<AnnotatedElement>concat(Stream.of(type), Stream.of(type.getDeclaredMethods()))
          .forEach(element -> Stream.of(element.getAnnotationsByType(Applies.class))
              .flatMap(applies -> Stream.of(applies.to()))
              .filter(unknown)
              .findFirst()
              .ifPresent(name -> {
                throw new Violation(new Reason.Declaration.Unknown(element == type
                    ? declaration.type().display()
                    : String.format("%s.%s", declaration.type().display(), ((Method) element).getName()), name));
              })));
    }

    /**
     * Checks every region bounding versions names only distributions reading
     * the line its bounds are read in, the one the nearest {@link Catalog}
     * names: each declaration's, and each of its methods'.
     *
     * @param registry the registry, finding each distribution's line
     */
    private void align(Registry registry) {
      applied().forEach((element, name) -> catalog(element).ifPresent(line -> regions(element).stream()
          .filter(region -> !region.bounds().equals(Applies.Region.Bounds.EVERY))
          .map(region -> region.distributions().stream()
              .filter(distribution -> !registry.line(Identity.parse(distribution)).equals(Optional.of(line)))
              .collect(Collectors.toSet()))
          .filter(strangers -> !strangers.isEmpty())
          .findFirst()
          .ifPresent(strangers -> {
            throw new Violation(new Reason.Registry.Unaligned(name, line.getSimpleName(), strangers));
          })));
    }

    /**
     * Checks every region's bounds read in their line, and its
     * {@code since} comes before its {@code before}: each declaration's, and
     * each of its methods'.
     *
     * @throws Violation with {@link Reason.Declaration.Fuzzy} when the line
     *                   can't read a bound, and with
     *                   {@link Reason.Declaration.Hollow} when the bounds run
     *                   backwards
     */
    private void ranged() {
      applied().forEach((element, name) -> catalog(element).ifPresent(line -> regions(element).stream()
          .map(Applies.Region::bounds)
          .forEach(bounds -> {
            Optional<Version<?>> since = bounds.since().map(bound -> read(name, line, bound, "since"));
            Optional<Version<?>> before = bounds.before().map(bound -> read(name, line, bound, "before"));
            if (since.isPresent() && before.isPresent() && since.get().order(before.get()) >= 0) {
              throw new Violation(new Reason.Declaration.Hollow(name, bounds.since().get(),
                  bounds.before().get()));
            }
          })));
    }

    /**
     * Reads one bound in its line.
     *
     * @param name    the declaration carrying it, as a refusal names it
     * @param line    the line's version type
     * @param bound   the bound as written
     * @param element the element it is written in, {@code since} or
     *                {@code before}
     * @return the version
     * @throws Violation with {@link Reason.Declaration.Fuzzy} when the line
     *                   can't read it
     */
    private static Version<?> read(String name, Class<? extends Version<?>> line, String bound, String element) {
      try {
        return Version.read(line, bound);
      } catch (IllegalArgumentException exception) {
        throw new Violation(new Reason.Declaration.Fuzzy(name, bound, element, line.getSimpleName(),
            exception.getMessage()), exception);
      }
    }

    /**
     * Lists every declaration, and every method of one, that carries
     * {@code @Applies}, the type itself always, each by the name a refusal
     * gives it.
     *
     * @return the elements and their names, in the order they were read
     */
    private Map<AnnotatedElement, String> applied() {
      Map<AnnotatedElement, String> found = new LinkedHashMap<>();
      declarations.forEach((type, declaration) -> {
        found.put(type, declaration.type().display());
        Stream.of(type.getDeclaredMethods())
            .filter(method -> method.getAnnotationsByType(Applies.class).length > 0)
            .forEach(method -> found.put(method, String.format("%s.%s", declaration.type().display(),
                method.getName())));
      });
      return found;
    }
  }
}
