package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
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
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Product;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.meta.action.Action;
import cat.tabbie.sdk.meta.action.Contributor;
import cat.tabbie.sdk.meta.attribute.Conditions;
import cat.tabbie.sdk.meta.attribute.Region;
import cat.tabbie.sdk.meta.registry.Contribution;
import cat.tabbie.sdk.meta.registry.Contributions;
import cat.tabbie.sdk.meta.registry.Registrable;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Compatibility;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Platform;
import cat.tabbie.sdk.target.Target;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * Everything tabbie knows of, read from every {@link Registration}: the types
 * each loaded module registers, by the {@link Registrable registrable kind}
 * each is a type of, the contributors to every action, and every registered
 * type's shapes. The distributions, by identifier and with the versions each
 * reads, are kept in a {@link Distribution.Registry}. A registry is read once,
 * when core loads its modules, and never changes.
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
 * <p>
 * Each action's contributors are chosen between by precedence, as
 * {@link Contributions} describes. The registry gathers every action's
 * {@link #replacements() replacements}, so core can show which module changes
 * what, and {@link #clashes() clashes}, so core can ask the user which
 * contributor to prefer.
 *
 * @param registrations registrations, in the order they were found
 * @param distributions every registered distribution, and the versions each
 *                      reads
 * @param actions       every action's contributors, by the action's
 *                      annotation
 * @param families      every registered content family
 * @param declarations  every registered type and every type nested in it,
 *                      as read, by type
 * @param records       every record Tabbie keeps, by its key
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Distribution.Registry distributions,
    @NonNull Map<Class<? extends Annotation>, Contributions<?>> actions,
    @NonNull Set<Class<? extends Artifact>> families,
    @NonNull Map<Class<?>, Declaration> declarations,
    @NonNull Map<String, Declaration> records) {

  /**
   * Copies the registrations, the actions, the families, the declarations
   * and the records.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    actions = Map.copyOf(actions);
    families = Set.copyOf(families);
    declarations = Map.copyOf(declarations);
    records = Map.copyOf(records);
  }

  /**
   * Reads registrations into a registry: what each listed type is, from its
   * {@link Registered} annotation and the registrable kind it is a type of,
   * the contributors its methods make, to every action, each with the module
   * declaring it, every distribution's catalog, and every registered type's
   * shapes.
   *
   * @param registrations registrations, in the order they were found
   * @return the registry
   * @throws Violation with a {@link Reason.Declaration} when a type the
   *                   registry reads breaks one of the SDK's {@link Rules},
   *                   or names in {@code @Applies(to)} a distribution no
   *                   module registers; with
   *                   {@link Reason.Registry.Duplicate} when a type is
   *                   registered twice, two distributions share an
   *                   identifier, two catalogs are equally near a
   *                   distribution, or a catalog lists a version twice; with
   *                   {@link Reason.Registry.Unregistered} when a registered
   *                   type is of no registrable kind, a distribution is not
   *                   an interface, or its identifier is not one; with
   *                   {@link Reason.Registry.Unreachable} when a
   *                   contribution's method or a catalog cannot be called;
   *                   and with {@link Reason.Registry.Unaligned} when a region
   *                   bounds versions for distributions reading different
   *                   catalogs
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
   * Returns one action's contributors, typed by its signature.
   *
   * @param <Call>    the action's signature
   * @param action    the action's annotation
   * @param signature the signature its {@link Action} names
   * @return its contributors, none when no module contributes to it
   * @throws IllegalArgumentException when the annotation is not an action, or
   *                                  its signature is another
   */
  public <Call> Contributions<Call> contributions(
      @NonNull Class<? extends Annotation> action,
      @NonNull Class<Call> signature) {
    return contributions(actions, distributions, action, signature);
  }

  /**
   * Chooses the contributor of an action for a subject at a target, as core
   * does before calling it: among the contributors whose conditions apply to
   * the target, the one that wins by precedence, or by the user's preference
   * among those precedence cannot decide between. It serves every action
   * alike: core installs an artifact by
   * {@code choose(Install.class, Install.Signature.class, artifact.getClass(),
   * target, platform)}, then calls the chosen contributor's
   * {@code call().install(artifact, context)}, and reads a place's
   * permissions from the chosen contribution's
   * {@link Contributions.Contributed#action(Class) action}.
   *
   * @param <Call>    the action's signature
   * @param action    the action's annotation
   * @param signature the signature its {@link Action} names
   * @param subject   the type the contributor acts on, or a subtype of it
   * @param target    the target to choose for
   * @param platform  the target's platform
   * @param preferred {@link Contributions.Contributed#identity() identities}
   *                  of the contributors the user prefers
   * @return the chosen contribution, its contributor ready to call, or empty
   *         when no contributor applies to the subject at the target
   * @throws IllegalArgumentException when the annotation is not an action of
   *                                  that signature
   * @throws Violation                with {@link Reason.Registry.Clash} when
   *                                  contributors clash at the target and the
   *                                  user prefers none of them
   */
  public <Call> Optional<Contributions.Contributed<Call>> choose(
      @NonNull Class<? extends Annotation> action,
      @NonNull Class<Call> signature,
      @NonNull Class<?> subject,
      @NonNull Target target,
      @NonNull Platform platform,
      @NonNull Set<String> preferred) {
    return switch (contributions(action, signature).choose(subject, distributions.target(target, platform),
        preferred)) {
      case Contribution.Concur<Call>(var chosen) -> chosen.stream().findFirst();
      case Contribution.Clash<Call> clash -> throw new Violation(new Reason.Registry.Clash(
          clash.contributors().stream()
              .map(Contributions.Contributed::identity)
              .collect(Collectors.toSet())));
    };
  }

  /**
   * Chooses the contributor of an action for a subject at a target, as
   * {@link #choose(Class, Class, Class, Target, Platform, Set)} does, when the
   * user prefers none.
   *
   * @param <Call>    the action's signature
   * @param action    the action's annotation
   * @param signature the signature its {@link Action} names
   * @param subject   the type the contributor acts on, or a subtype of it
   * @param target    the target to choose for
   * @param platform  the target's platform
   * @return the chosen contribution, its contributor ready to call, or empty
   *         when none applies
   * @throws IllegalArgumentException as the full form throws
   * @throws Violation                as the full form throws
   */
  public <Call> Optional<Contributions.Contributed<Call>> choose(
      @NonNull Class<? extends Annotation> action,
      @NonNull Class<Call> signature,
      @NonNull Class<?> subject,
      @NonNull Target target,
      @NonNull Platform platform) {
    return choose(action, signature, subject, target, platform, Set.of());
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
    Set<String> names = distributions.names(distribution);
    return declarations.entrySet().stream()
        .filter(entry -> entry.getValue().installed())
        .filter(entry -> owner(entry.getKey())
            .filter(owner -> owner.isAssignableFrom(family) || family.isAssignableFrom(owner))
            .filter(Artifact.class::isAssignableFrom)
            .isPresent())
        .anyMatch(entry -> conditions(entry.getKey()).regions().stream()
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
    Deque<Class<?>> pending = new ArrayDeque<>(distributions.type(distribution).stream().toList());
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
    Set<String> names = distributions.names(build.distribution());
    boolean installed = declarations.entrySet().stream()
        .filter(entry -> entry.getValue().installed())
        .filter(entry -> owner(entry.getKey())
            .flatMap(distributions::id)
            .filter(owner -> names.contains(owner.canonical()))
            .isPresent())
        .anyMatch(entry -> conditions(entry.getKey()).regions().stream()
            .anyMatch(region -> region.appliesTo(names) && region.appliesTo(build.environment())
                && build.targets().stream().anyMatch(candidate -> region.versions().appliesTo(candidate.version()))));
    if (!installed) {
      throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(),
          build.content().iterator().next().getClass().getName()));
    }
  }

  /**
   * Lists where one module's contributor is chosen over another module's, for
   * every action.
   *
   * @return replacements, empty when no two modules' contributors meet
   */
  public List<Contributions.Replacement> replacements() {
    return actions.values().stream()
        .flatMap(contributions -> contributions.replacements().stream())
        .toList();
  }

  /**
   * Lists every clash, for every action. Core shows each to the user, naming
   * every contributor in it, and the user's pick joins the preferences core
   * chooses with.
   *
   * @return clashes, empty when precedence decides every meeting
   */
  public List<Contribution.Clash<?>> clashes() {
    return actions.values().stream()
        .<Contribution.Clash<?>>flatMap(contributions -> contributions.clashes().stream())
        .toList();
  }

  /**
   * Returns one action's contributors, typed by its signature, from those read.
   */
  @SuppressWarnings("unchecked")
  private static <Call> Contributions<Call> contributions(
      Map<Class<? extends Annotation>, Contributions<?>> actions,
      Distribution.Registry distributions,
      Class<? extends Annotation> action,
      Class<Call> signature) {
    Action marked = Optional.ofNullable(action.getAnnotation(Action.class))
        .filter(found -> found.value() == signature)
        .orElseThrow(() -> new IllegalArgumentException(String.format("@%s is not an action whose signature is %s.",
            action.getSimpleName(), signature.getName())));
    Contributions<?> found = actions.get(action);
    return found == null
        ? new Contributions<>(marked.cardinality(), List.of(), distributions.names())
        : (Contributions<Call>) found;
  }

  /**
   * Reads one method's contribution to one action, with the module declaring
   * it.
   */
  @SuppressWarnings("unchecked")
  private static Contributions.Contributed<Object> contributed(Method method, Annotation annotation, Action action) {
    return new Contributions.Contributed<>(method.getDeclaringClass().getModule(), annotation,
        Contributor.of(method, annotation, (Class<Object>) action.value()));
  }

  /**
   * One reading of registrations: what each type registers, contributes and
   * declares, gathered as the types are read, then checked together.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  private static final class Reading {

    Map<Class<?>, Set<Class<?>>> types = new LinkedHashMap<>();

    Map<Identity<Distribution>, Class<? extends Distribution>> distributions = new LinkedHashMap<>();

    Map<Class<? extends Annotation>, List<Contributions.Contributed<Object>>> contributed = new LinkedHashMap<>();

    Map<Class<?>, Declaration> declarations = new LinkedHashMap<>();

    /**
     * Reads one listed type: its registration, its declaration and those of
     * the types nested in it, and the contributions its methods make.
     */
    void read(Class<?> type) {
      Optional.ofNullable(type.getAnnotation(Registered.class)).ifPresent(registered -> register(type,
          registered.value()));
      declare(type);
      for (Method method : type.getDeclaredMethods()) {
        for (Annotation annotation : method.getAnnotations()) {
          Optional.ofNullable(annotation.annotationType().getAnnotation(Action.class))
              .map(action -> contributed(method, annotation, action))
              .ifPresent(found -> contributed.computeIfAbsent(annotation.annotationType(), _ -> new ArrayList<>())
                  .add(found));
        }
      }
    }

    /**
     * Checks what was read together, and makes the registry.
     */
    Registry registry(List<Registration> registrations) {
      Distribution.Registry vocabulary = Distribution.Registry.of(distributions);
      Map<Class<? extends Annotation>, Contributions<?>> actions = new LinkedHashMap<>();
      contributed.forEach((action, found) -> actions.put(action, new Contributions<>(
          action.getAnnotation(Action.class).cardinality(), found, vocabulary.names())));
      known(vocabulary, actions);
      align(vocabulary, actions);
      Set<Class<? extends Artifact>> families = types.getOrDefault(Artifact.class, Set.of()).stream()
          .<Class<? extends Artifact>>map(family -> family.asSubclass(Artifact.class))
          .collect(Collectors.toCollection(LinkedHashSet::new));
      Map<String, Declaration> records = new LinkedHashMap<>();
      declarations.values().forEach(declaration -> declaration.key().ifPresent(key -> {
        if (records.putIfAbsent(key, declaration) != null) {
          throw new Violation(new Reason.Registry.Duplicate(key));
        }
      }));
      return new Registry(registrations, vocabulary, actions, families, declarations, records);
    }

    /**
     * Registers one type as a type of its kind, and a distribution by its
     * identifier too.
     */
    private void register(Class<?> type, String id) {
      Class<?> kind = kind(type).orElseThrow(() -> new Violation(new Reason.Registry.Unregistered(type.getName())));
      if (!types.computeIfAbsent(kind, _ -> new LinkedHashSet<>()).add(type)) {
        throw new Violation(new Reason.Registry.Duplicate(type.getName()));
      }
      if (kind != Distribution.class) {
        return;
      }
      if (!type.isInterface()) {
        throw new Violation(new Reason.Registry.Unregistered(String.format(
            "%s, a distribution that is not an interface", type.getName())));
      }
      Identity<Distribution> parsed;
      try {
        parsed = Identity.parse(id);
      } catch (IllegalArgumentException exception) {
        throw new Violation(new Reason.Registry.Unregistered(String.format("%s, registered as \"%s\"",
            type.getName(), id)));
      }
      if (distributions.putIfAbsent(parsed, type.asSubclass(Distribution.class)) != null) {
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
     * contribution's, and each declaration's own.
     */
    private void known(
        Distribution.Registry vocabulary,
        Map<Class<? extends Annotation>, Contributions<?>> actions) {
      Predicate<String> unknown = name -> vocabulary.type(Identity.parse(name)).isEmpty();
      actions.values().forEach(contributions -> contributions.contributions().stream()
          .map(Contributions.Contributed::contributor)
          .forEach(contributor -> contributor.conditions().regions().stream()
              .flatMap(region -> region.distributions().stream())
              .filter(unknown)
              .findFirst()
              .ifPresent(name -> {
                throw new Violation(new Reason.Declaration.Unknown(contributor.name(), name));
              })));
      declarations.forEach((type, declaration) -> Stream.of(type.getAnnotationsByType(Applies.class))
          .flatMap(applies -> Stream.of(applies.to()))
          .filter(unknown)
          .findFirst()
          .ifPresent(name -> {
            throw new Violation(new Reason.Declaration.Unknown(declaration.type().display(), name));
          }));
    }
  }

  /**
   * Finds the family or distribution a type belongs to: itself, or the
   * nearest type it is written in, that the registry registered.
   */
  private Optional<Class<?>> owner(Class<?> type) {
    return Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getEnclosingClass)
        .filter(each -> families.contains(each) || distributions.id(each).isPresent())
        .findFirst();
  }

  /**
   * Reads what a type's {@code @Applies} declarations say together: its own,
   * within those of each type it is written in, outwards.
   */
  private static Conditions conditions(Class<?> type) {
    return Conditions.of(Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getEnclosingClass)
        .map(each -> List.of(each.getAnnotationsByType(Applies.class)))
        .toList()
        .reversed());
  }

  /**
   * Checks every region bounding versions names distributions reading one
   * catalog, since its bounds are read in it.
   */
  private static void align(
      Distribution.Registry distributions,
      Map<Class<? extends Annotation>, Contributions<?>> actions) {
    actions.forEach((action, contributions) -> contributions.contributions().stream()
        .map(Contributions.Contributed::contributor)
        .forEach(contributor -> contributor.conditions().regions().stream()
            .filter(region -> !region.versions().equals(Region.Range.EVERY))
            .filter(region -> region.distributions().stream()
                .map(name -> distributions.catalogued(Identity.parse(name)))
                .distinct()
                .count() > 1)
            .findFirst()
            .ifPresent(region -> {
              throw new Violation(new Reason.Registry.Unaligned(String.format("@%s %s", action.getSimpleName(),
                  contributor.name()), region.distributions()));
            })));
  }

  /**
   * Finds the registrable kind a type is a type of: the nearest of its
   * supertypes marked {@link Registrable}, itself excluded.
   */
  private static Optional<Class<?>> kind(Class<?> type) {
    Deque<Class<?>> pending = new ArrayDeque<>(supertypes(type).toList());
    Set<Class<?>> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Class<?> next = pending.removeFirst();
      if (!seen.add(next)) {
        continue;
      }
      if (next.isAnnotationPresent(Registrable.class)) {
        return Optional.of(next);
      }
      supertypes(next).forEach(pending::addLast);
    }
    return Optional.empty();
  }

  /**
   * Lists a type's direct supertypes.
   */
  private static Stream<Class<?>> supertypes(Class<?> type) {
    return Stream.concat(Stream.ofNullable(type.getSuperclass()), Stream.of(type.getInterfaces()));
  }
}
