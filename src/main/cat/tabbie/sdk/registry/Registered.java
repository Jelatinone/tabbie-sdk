package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Relation;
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
@Ruled({Registered.NamesIdentifier.class, Registered.NamedOnce.class})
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
   * A registered type, by the identifier it names.
   *
   * @param about    the registered type
   * @param identity the identifier
   */
  record Named(@NonNull Type about, @NonNull Identity<?> identity) implements Fact {
  }

  /**
   * A registered type's identifier reads as one, such as
   * {@code acme:modded}. One that doesn't is refused, so it names nothing.
   */
  record NamesIdentifier() implements Rule.Compile<Named> {

    @Override
    public Outcome<Named> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      String id = type.annotation(Registered.class).flatMap(registered -> registered.string("value")).orElse("");
      try {
        return Outcome.of(new Named(type, Identity.parse(id)));
      } catch (IllegalArgumentException exception) {
        return Outcome.refused(Reason.Declaration.of(NamesIdentifier.class, type.display(),
            "%s is registered, so it names its identifier rather than \"%s\".", id)
            .withFix(new Fix.Write("@Registered(\"acme:modded\")")));
      }
    }
  }

  /**
   * An identifier names one type: while a module compiles, one of its own,
   * and once loaded, one of any module's.
   *
   * @param named the registered type
   * @param every every registered type
   */
  record NamedOnce(
      @Require(NamesIdentifier.class) @NonNull Named named,
      @Require(NamesIdentifier.class) @NonNull Relation<Named> every) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return every.stream()
          .filter(other -> !other.about().equals(element) && other.identity().equals(named.identity()))
          .findFirst()
          .map(other -> Reason.Declaration.of(NamedOnce.class, element.display(),
              "%s is registered as %s, and so is %s.", named.identity(), other.about().display())
              .withFix(new Fix.Help("Give each an identifier of its own.")));
    }
  }
}
