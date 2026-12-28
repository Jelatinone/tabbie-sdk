package cat.tabbie.sdk.target;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Relation;
import lombok.NonNull;

/**
 * One part of where a declaration applies, as an {@link Applies.Scope} holds
 * it: a record of the values the part can take. Distributions, environments
 * and platforms are listed one by one, nested here; versions are
 * {@link Bounded}, every version or those its kind's bounds hold, placed by
 * their line's order.
 *
 * <p>
 * A nearer declaration only narrows the part around it: a part reads within
 * another as the values both have, names nothing outside the parts around
 * it, and contains another when it has every value the other has.
 *
 * @param <Value> the kind of value the part holds
 * @param <Self>  the part's own type
 */
public sealed interface Region<Value, Self extends Region<Value, Self>>
    permits Region.Distributions, Bounded, Region.Environments, Region.Platforms {

  /**
   * Whether the part has a value.
   *
   * @param value the value
   * @return true when it has it
   */
  boolean appliesTo(@NonNull Value value);

  /**
   * Reads this part within one enclosing it: the values both have.
   *
   * @param enclosing the part enclosing it
   * @return the values both have, or empty when they share none
   */
  @NonNull
  Optional<Self> within(@NonNull Self enclosing);

  /**
   * Whether this part has every value another has.
   *
   * @param other the other part
   * @return true when it is at least as wide
   */
  boolean contains(@NonNull Self other);

  /**
   * Gives what this part names outside every part enclosing it, which a
   * nearer declaration can't name, since it only narrows. A part naming
   * every value names none of them, and takes the parts around it.
   *
   * @param enclosing the parts enclosing it, together
   * @return the values it names that none of them has, empty when there are
   *         none
   */
  @NonNull
  List<Value> outside(@NonNull Collection<Self> enclosing);

  /**
   * The distributions a declaration applies to: each registered distribution
   * it names, and every one extending it.
   *
   * @param values the distributions, empty for every distribution
   */
  record Distributions(@NonNull Set<Type> values) implements Region<Type, Distributions> {

    /**
     * Every distribution.
     */
    public static final Distributions EVERY = new Distributions(Set.of());

    /**
     * Copies the distributions.
     */
    public Distributions {
      values = Set.copyOf(values);
    }

    /**
     * Gives the distributions a declaration names: each registered
     * distribution by one of its identities, and every registered type
     * extending one of them.
     *
     * @param identities the identities it names, none for every distribution
     * @param named      every registered type
     * @return the distributions
     * @throws IllegalArgumentException when no registered distribution has
     *                                  one of the identities
     */
    public static Distributions of(
        @NonNull Set<Identity<Distribution>> identities,
        @NonNull Relation<Registered.Named> named) {
      return extending(identities.stream()
          .map(identity -> registered(identity, named).orElseThrow(() -> new IllegalArgumentException(
              String.format("No loaded module registers the distribution %s.", identity.canonical()))))
          .toList(), named);
    }

    /**
     * Gives registered distributions, each with every registered type
     * extending it, as a type laid out in one applies to.
     *
     * @param distributions the registered distributions, none for every
     *                      distribution
     * @param named         every registered type
     * @return the distributions
     */
    public static Distributions extending(
        @NonNull Collection<Type> distributions,
        @NonNull Relation<Registered.Named> named) {
      return new Distributions(named.stream()
          .map(Registered.Named::about)
          .filter(each -> distributions.stream().anyMatch(each::is))
          .collect(Collectors.toSet()));
    }

    /**
     * Finds the registered distribution an identity names.
     *
     * @param identity the identity
     * @param named    every registered type
     * @return the distribution, or empty when none is registered by it
     */
    public static Optional<Type> registered(
        @NonNull Identity<Distribution> identity,
        @NonNull Relation<Registered.Named> named) {
      return named.stream()
          .filter(each -> each.identity().equals(identity) && each.about().is(Distribution.class))
          .map(Registered.Named::about)
          .findFirst();
    }

    @Override
    public boolean appliesTo(@NonNull Type distribution) {
      return values.isEmpty() || values.contains(distribution);
    }

    @Override
    public Optional<Distributions> within(@NonNull Distributions enclosing) {
      return Region.shared(values, enclosing.values).map(Distributions::new);
    }

    @Override
    public boolean contains(@NonNull Distributions other) {
      return Region.wider(values, other.values);
    }

    @Override
    public List<Type> outside(@NonNull Collection<Distributions> enclosing) {
      return Region.unlisted(values, enclosing.stream().map(Distributions::values).toList());
    }
  }

  /**
   * The environments a declaration applies to.
   *
   * @param values the environments, empty for every environment
   */
  record Environments(@NonNull Set<Environment> values) implements Region<Environment, Environments> {

    /**
     * Every environment.
     */
    public static final Environments EVERY = new Environments(Set.of());

    /**
     * Copies the environments.
     */
    public Environments {
      values = Set.copyOf(values);
    }

    @Override
    public boolean appliesTo(@NonNull Environment environment) {
      return values.isEmpty() || values.contains(environment);
    }

    @Override
    public Optional<Environments> within(@NonNull Environments enclosing) {
      return Region.shared(values, enclosing.values).map(Environments::new);
    }

    @Override
    public boolean contains(@NonNull Environments other) {
      return Region.wider(values, other.values);
    }

    @Override
    public List<Environment> outside(@NonNull Collection<Environments> enclosing) {
      return Region.unlisted(values, enclosing.stream().map(Environments::values).toList());
    }
  }

  /**
   * The platforms a declaration applies to.
   *
   * @param values the platforms, empty for every platform
   */
  record Platforms(@NonNull Set<Platform> values) implements Region<Platform, Platforms> {

    /**
     * Every platform.
     */
    public static final Platforms EVERY = new Platforms(Set.of());

    /**
     * Copies the platforms.
     */
    public Platforms {
      values = Set.copyOf(values);
    }

    @Override
    public boolean appliesTo(@NonNull Platform platform) {
      return values.isEmpty() || values.contains(platform);
    }

    @Override
    public Optional<Platforms> within(@NonNull Platforms enclosing) {
      return Region.shared(values, enclosing.values).map(Platforms::new);
    }

    @Override
    public boolean contains(@NonNull Platforms other) {
      return Region.wider(values, other.values);
    }

    @Override
    public List<Platform> outside(@NonNull Collection<Platforms> enclosing) {
      return Region.unlisted(values, enclosing.stream().map(Platforms::values).toList());
    }
  }

  /**
   * Gives the values two listed parts both have, where an empty part has
   * every value.
   *
   * @param <Value>   the kind of value
   * @param nearer    the nearer part's values
   * @param enclosing the enclosing part's values
   * @return the values both have, the other's when one is every value, or
   *         empty when they share none
   */
  private static <Value> Optional<Set<Value>> shared(Set<Value> nearer, Set<Value> enclosing) {
    if (nearer.isEmpty() || enclosing.isEmpty()) {
      return Optional.of(nearer.isEmpty() ? enclosing : nearer);
    }
    Set<Value> shared = nearer.stream()
        .filter(enclosing::contains)
        .collect(Collectors.toSet());
    return shared.isEmpty() ? Optional.empty() : Optional.of(shared);
  }

  /**
   * Whether a listed part has every value another has, where an empty part
   * has every value.
   *
   * @param <Value> the kind of value
   * @param values  the part's values
   * @param other   the other part's values
   * @return true when it is at least as wide
   */
  private static <Value> boolean wider(Set<Value> values, Set<Value> other) {
    return values.isEmpty() || !other.isEmpty() && values.containsAll(other);
  }

  /**
   * Gives the values a listed part names that no enclosing part has, where
   * an empty part has every value.
   *
   * @param <Value>   the kind of value
   * @param values    the part's values
   * @param enclosing the enclosing parts' values
   * @return the values none of them has
   */
  private static <Value> List<Value> unlisted(Set<Value> values, Collection<Set<Value>> enclosing) {
    return values.stream()
        .filter(value -> enclosing.stream().noneMatch(each -> each.isEmpty() || each.contains(value)))
        .toList();
  }
}
