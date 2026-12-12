package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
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
 * loader, names all of them at once. A {@link cat.tabbie.sdk.metatabbie.Coat
 * Coat} kind's identifier keys the parameters each of its layers keeps, and a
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
@Ruled(Registered.NamesIdentifier.class)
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
   *
   * @param type the declared type
   */
  record NamesIdentifier(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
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
}
