package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Names a type by its identifier, such as {@code acme:modded}, and makes it a
 * root tabbie reads. Registering is how a module tells tabbie what it adds.
 * While the module compiles, its registered types are listed in its
 * {@link Registration} index, and when it loads, the registry reads each one,
 * with every type nested in it, as declarations. What a registered type and
 * the types in it keep is keyed by its identifier, and its shapes' paths start
 * at it.
 *
 * <p>
 * It means the same on every type. What a type is beyond its name comes from
 * what it extends, whose own rules add to it. A
 * {@link cat.tabbie.sdk.distribution.Distribution distribution} goes by its
 * identifier and by that of every registered type it extends, so a type every
 * distribution of a kind extends, such as {@code acme:loader} for every mod
 * loader, names all of them at once. A {@link cat.tabbie.sdk.metatabbie.Patch
 * patch}'s identifier keys the parameters each one a Cat holds keeps, and a
 * content {@link cat.tabbie.sdk.content.Artifact family}'s keys what it keeps.
 *
 * <p>
 * The names users see come from {@link #shown()}: the singular and the plural,
 * or the singular alone, used for both. With none given, the type's simple
 * name split at its capitals is used for both, so {@code GameSettings} is
 * shown as "Game Settings". No plural is ever derived.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Registered.NamesIdentifier.class, Registered.Lists.class, Registered.Claims.class})
public @interface Registered {

  /**
   * Returns the identifier the type is registered by, such as
   * {@code acme:modded}, in the form
   * {@link cat.tabbie.sdk.catalog.Identity#parse(String)} parses.
   *
   * @return the identifier
   */
  String value();

  /**
   * Returns the names users see: the singular and the plural, or the
   * singular alone, used for both, such as {@code {"World", "Worlds"}}.
   *
   * @return one or two names, or none to show the simple name split at its
   *         capitals
   */
  String[] shown() default {};

  /**
   * A registered type's identifier reads as one, such as
   * {@code acme:modded}.
   */
  record NamesIdentifier() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.annotation(Registered.class)
          .map(registered -> registered.strings("value").stream().findFirst().orElse(""))
          .filter(id -> !parses(id))
          .map(id -> Reason.Declaration.of(NamesIdentifier.class, type.display(),
              "%s is registered, so it names its identifier rather than \"%s\".", id)
              .withFix(new Fix.Write("@Registered(\"acme:modded\")")));
    }

    /**
     * Whether an identifier reads as one.
     *
     * @param id the identifier, as written
     * @return true when {@link Identity#parse(String)} reads it
     */
    private static boolean parses(String id) {
      try {
        Identity.parse(id);
        return true;
      } catch (IllegalArgumentException exception) {
        return false;
      }
    }
  }

  /**
   * Lists a registered type in its module's index, as the processor writes
   * it.
   *
   * @param registered the annotation
   */
  @Require(NamesIdentifier.class)
  record Lists(@NonNull Registered registered) implements Rule.Compile<Registration.Entry> {

    @Override
    public Outcome<Registration.Entry> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return Outcome.of(new Registration.Entry(type.binary(), type.qualified(),
          Identity.parse(registered.value()).canonical()));
    }
  }

  /**
   * Claims a registered type's identifier, as the registry loads it.
   *
   * @param registered the annotation
   * @param loaded     the registered type, as loaded
   */
  @Require(NamesIdentifier.class)
  record Claims(@NonNull Registered registered, @NonNull Class<?> loaded) implements Rule.Runtime<Id> {

    @Override
    public Outcome<Id> process(@NonNull Element element) {
      return Outcome.of(new Id(Identity.parse(registered.value()), loaded));
    }
  }

  /**
   * A registered type, by the identifier it claims: no two modules register
   * types by one identifier.
   *
   * @param identity the identifier
   * @param type     the registered type
   */
  record Id(@NonNull Identity<?> identity, @NonNull Class<?> type) implements Claim {

    @Override
    public String name() {
      return identity.toString();
    }

    /**
     * Finds the type registered by an identifier, read as a kind.
     *
     * @param <Kind>   the kind
     * @param registry the registry
     * @param id       the identifier
     * @param kind     the kind it is read as, such as
     *                 {@code Distribution.class}
     * @return its type, or empty when none is registered by it, or it isn't
     *         of that kind
     */
    public static <Kind> Optional<Class<? extends Kind>> named(@NonNull Registry registry,
        @NonNull Identity<Kind> id, @NonNull Class<Kind> kind) {
      return registry.claimed(Id.class).stream()
          .filter(each -> each.identity().equals(id))
          .map(Id::type)
          .findFirst()
          .filter(kind::isAssignableFrom)
          .map(type -> type.asSubclass(kind));
    }

    /**
     * Lists every type registered as a kind, by identifier.
     *
     * @param <Kind>   the kind
     * @param registry the registry
     * @param kind     the kind, such as {@code Distribution.class}
     * @return the types of that kind, by identifier, in the order they were
     *         read, empty when none is registered
     */
    public static <Kind> Map<Identity<Kind>, Class<? extends Kind>> named(@NonNull Registry registry,
        @NonNull Class<Kind> kind) {
      Map<Identity<Kind>, Class<? extends Kind>> found = new LinkedHashMap<>();
      registry.claimed(Id.class).stream()
          .filter(each -> kind.isAssignableFrom(each.type()))
          .forEach(each -> found.put(Identity.parse(each.identity().canonical()), each.type().asSubclass(kind)));
      return Collections.unmodifiableMap(found);
    }

    /**
     * Finds the identifier a type is registered by.
     *
     * @param registry the registry
     * @param type     the type
     * @return its identifier, or empty when it is not registered
     */
    public static Optional<Identity<?>> of(@NonNull Registry registry, @NonNull Class<?> type) {
      return registry.claimed(Id.class).stream()
          .filter(each -> each.type().equals(type))
          .<Identity<?>>map(Id::identity)
          .findFirst();
    }

    /**
     * Finds the registered type a type belongs to: itself, or the nearest
     * type it is written in that is registered.
     *
     * @param registry the registry
     * @param type     the type
     * @return the owner, or empty when none is registered
     */
    public static Optional<Class<?>> owner(@NonNull Registry registry, @NonNull Class<?> type) {
      return Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getEnclosingClass)
          .filter(each -> of(registry, each).isPresent())
          .findFirst();
    }
  }
}
