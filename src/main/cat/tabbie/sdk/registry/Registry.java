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
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Product;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.meta.action.Action;
import cat.tabbie.sdk.meta.action.Contributor;
import cat.tabbie.sdk.meta.action.Install;
import cat.tabbie.sdk.meta.action.Place;
import cat.tabbie.sdk.meta.attribute.Region;
import cat.tabbie.sdk.meta.registry.Contribution;
import cat.tabbie.sdk.meta.registry.Contributions;
import cat.tabbie.sdk.meta.registry.Registrable;
import cat.tabbie.sdk.target.Platform;
import cat.tabbie.sdk.target.Target;
import lombok.NonNull;

/**
 * Everything tabbie knows of, read from every {@link Registration}: the types
 * each loaded module registers, by the {@link Registrable registrable kind}
 * each is a type of, and the contributors to every action. The distributions,
 * by identifier and with the versions each reads, are kept in a
 * {@link Distribution.Registry}, and the content families and their installs
 * in an {@link Artifact.Registry}, typed views over the same contributors. A registry is read once, when core loads
 * its modules, and never changes.
 *
 * <p>
 * Each action's contributors are chosen between by precedence, as
 * {@link Contributions} describes. The registry gathers every action's
 * {@link #replacements() replacements}, so core can show which module changes
 * what, and {@link #clashes() clashes}, so core can ask the user which
 * contributor to prefer, and {@link #check(Product.Build) checks} a release
 * places everything its contributors act on.
 *
 * @param registrations registrations, in the order they were found
 * @param distributions every registered distribution, and the versions each
 *                      reads
 * @param actions       every action's contributors, by the action's
 *                      annotation
 * @param artifacts     every registered content family, and the installs
 *                      contributed for them
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Distribution.Registry distributions,
    @NonNull Map<Class<? extends Annotation>, Contributions<?>> actions,
    @NonNull Artifact.Registry artifacts) {

  /**
   * Copies the registrations and the actions.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    actions = Map.copyOf(actions);
  }

  /**
   * Reads registrations into a registry: what each listed type is, from its
   * {@link Registered} annotation and the registrable kind it is a type of,
   * the contributors its methods make, to every action, each with the module
   * declaring it, and every distribution's catalog.
   *
   * @param registrations registrations, in the order they were found
   * @return the registry
   * @throws Violation with {@link Reason.Registry.Duplicate} when a type is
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
    Map<Class<?>, Set<Class<?>>> types = new LinkedHashMap<>();
    Map<Identity<Distribution>, Class<? extends Distribution>> distributions = new LinkedHashMap<>();
    Map<Class<? extends Annotation>, List<Contributions.Contributed<Object>>> contributed = new LinkedHashMap<>();
    for (Registration registration : registrations) {
      for (Class<?> type : registration.types()) {
        Optional.ofNullable(type.getAnnotation(Registered.class))
            .ifPresent(registered -> register(type, registered.value(), types, distributions));
        for (Method method : type.getDeclaredMethods()) {
          for (Annotation annotation : method.getAnnotations()) {
            Optional.ofNullable(annotation.annotationType().getAnnotation(Action.class))
                .map(action -> contributed(method, annotation, action))
                .ifPresent(found -> contributed.computeIfAbsent(annotation.annotationType(), _ -> new ArrayList<>())
                    .add(found));
          }
        }
      }
    }
    Distribution.Registry vocabulary = Distribution.Registry.of(distributions);
    Map<Class<? extends Annotation>, Contributions<?>> actions = new LinkedHashMap<>();
    contributed.forEach((action, found) -> actions.put(action, new Contributions<>(
        action.getAnnotation(Action.class).cardinality(), found, vocabulary.names())));
    align(vocabulary, actions);
    Set<Class<? extends Artifact>> families = types.getOrDefault(Artifact.class, Set.of()).stream()
        .<Class<? extends Artifact>>map(family -> family.asSubclass(Artifact.class))
        .collect(Collectors.toCollection(LinkedHashSet::new));
    return new Registry(registrations, vocabulary, actions, new Artifact.Registry(vocabulary, families,
        contributions(actions, vocabulary, Install.class, Install.Signature.class),
        contributions(actions, vocabulary, Place.class, Place.Signature.class)));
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
   * Checks a release places everything its contributors act on: for every
   * contributor of every action applying to the release, a {@link Place}
   * applies for its subject and for what its closure
   * {@link cat.tabbie.sdk.meta.action.Closure#beneath() acts beneath}, and a
   * place applies for every distributable of the release. A distribution is
   * the Cat's root itself, so it needs no place. A contributor applies to the
   * release when one of its regions applies to the release's distribution and
   * environment, and to the version of one of its targets, on some platform;
   * a place for a type serves its subtypes too. Which of several applying
   * places is chosen is precedence's to say, not this check's.
   *
   * @param build release to check
   * @throws Violation with {@link Reason.Registry.Incomplete} when something a
   *                   contributor acts on or beneath, or a distributable, has
   *                   no applying place
   */
  public void check(@NonNull Product.Build build) {
    Set<String> names = distributions.names(build.distribution());
    Predicate<Contributor<Class<?>, ?>> applying = contributor -> contributor.conditions().regions().stream()
        .anyMatch(region -> region.appliesTo(names) && region.appliesTo(build.environment())
            && build.targets().stream().anyMatch(candidate -> region.versions().appliesTo(candidate.version())));
    List<Class<?>> placed = contributions(Place.class, Place.Signature.class).contributions().stream()
        .map(Contributions.Contributed::contributor)
        .filter(applying)
        .<Class<?>>map(Contributor::subject)
        .toList();
    Predicate<Class<?>> unplaced = type -> !Distribution.class.isAssignableFrom(type)
        && placed.stream().noneMatch(place -> place.isAssignableFrom(type));
    actions.forEach((action, contributions) -> contributions.contributions().stream()
        .map(Contributions.Contributed::contributor)
        .filter(applying)
        .forEach(contributor -> Stream.concat(Stream.of(contributor.subject()),
                contributor.closure().beneath().stream())
            .filter(unplaced)
            .findFirst()
            .ifPresent(type -> {
              throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(), type.getName(),
                  Optional.of(String.format("@%s %s", action.getSimpleName(), contributor.name()))));
            })));
    build.content().stream()
        .<Class<?>>map(Object::getClass)
        .filter(unplaced)
        .findFirst()
        .ifPresent(type -> {
          throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(), type.getName(),
              Optional.empty()));
        });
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
   * Registers one type as a type of its kind, and a distribution by its
   * identifier too.
   */
  private static void register(
      Class<?> type,
      String id,
      Map<Class<?>, Set<Class<?>>> types,
      Map<Identity<Distribution>, Class<? extends Distribution>> distributions) {
    Class<?> kind = kind(type).orElseThrow(() -> new Violation(new Reason.Registry.Unregistered(type.getName())));
    if (!types.computeIfAbsent(kind, _ -> new LinkedHashSet<>()).add(type)) {
      throw new Violation(new Reason.Registry.Duplicate(type.getName()));
    }
    if (kind == Distribution.class) {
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
