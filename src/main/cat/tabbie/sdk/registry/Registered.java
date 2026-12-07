package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Collar;
import lombok.NonNull;


/**
 * Registers a type with tabbie, as a type of the kind it extends: a
 * {@link cat.tabbie.sdk.distribution.Distribution distribution}, a
 * {@link cat.tabbie.sdk.metatabbie.Collar Collar} kind or a content
 * {@link cat.tabbie.sdk.content.Artifact family}. Registering is how a module
 * tells tabbie what it adds. While the module compiles, its registered types
 * are listed in its {@link Registration} index; the registry reads what each
 * type is from this annotation, and from its kind, when it loads the module,
 * with every type nested in it.
 *
 * <p>
 * A distribution is registered by its identifier, such as
 * {@code acme:modded}, and a type every distribution of a kind extends,
 * such as {@code acme:loader} for every mod loader,
 * is registered the same way, so a declaration can name all of them at once.
 * Names nest as the types do: a distribution goes by its own identifier and by
 * that of every registered type it extends. A Collar kind is registered by
 * its identifier too, such as {@code acme:world}, which keys the
 * parameters each Collar keeps.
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
@Ruled({Registered.ExtendsAKind.class, Registered.FamilyNamesNoIdentifier.class, Registered.KindIsInterface.class,
    Registered.NamesIdentifier.class})
public @interface Registered {

  /**
   * Returns the identifier a distribution or a Collar kind is registered by,
   * such as {@code acme:modded}, in the form
   * {@link cat.tabbie.sdk.catalog.Identity#parse(String)} parses. A family
   * names none.
   *
   * @return the identifier, or empty for a family
   */
  String value() default "";

  /**
   * Returns the names users see: the singular and the plural, or the
   * singular alone, used for both, such as {@code {"World", "Worlds"}}.
   *
   * @return one or two names, or none to show the simple name split at its
   *         capitals
   */
  String[] shown() default {};

  /**
   * A registered type is a distribution, a Collar kind or a content family.
   *
   * @param type the declared type
   */
  record ExtendsAKind(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.has(Registered.class) && kind(type).isEmpty()
          ? Optional.of(Reason.Declaration.of(ExtendsAKind.class, type.display(),
              "%s is registered, but is neither a distribution, a Collar kind nor a content family.")
              .withFix(new Fix.Help("Extend Distribution, Collar or Artifact.")))
          : Optional.empty();
    }

    /**
     * Finds the kind a type is a type of: the first of the kinds it extends.
     *
     * @param type the type, as a reader sees it
     * @return the kind, or empty when it extends none
     */
    static Optional<Class<?>> kind(@NonNull Declaration.Type type) {
      return Stream.<Class<?>>of(Distribution.class, Collar.class, Artifact.class)
          .filter(type::is)
          .findFirst();
    }

    /**
     * Names a kind as a message does.
     *
     * @param kind the kind
     * @return {@code distribution}, {@code Collar kind} or
     *         {@code content family}
     */
    static String noun(@NonNull Class<?> kind) {
      if (kind == Distribution.class) {
        return "distribution";
      }
      return kind == Collar.class ? "Collar kind" : "content family";
    }
  }

  /**
   * A content family registers itself, so it names no identifier.
   *
   * @param type the declared type
   */
  @Rule.After(ExtendsAKind.class)
  record FamilyNamesNoIdentifier(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.annotation(Registered.class)
          .filter(registered -> ExtendsAKind.kind(type).filter(Artifact.class::equals).isPresent())
          .flatMap(registered -> registered.string("value"))
          .map(id -> Reason.Declaration.of(FamilyNamesNoIdentifier.class, type.display(),
              "%s registers itself, so it names no identifier; only a distribution or a Collar kind does.")
              .withFix(new Fix.Write("@Registered")));
    }
  }

  /**
   * A distribution or a Collar kind is an interface, never instantiated.
   *
   * @param type the declared type
   */
  @Rule.After(ExtendsAKind.class)
  record KindIsInterface(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.annotation(Registered.class)
          .flatMap(registered -> ExtendsAKind.kind(type))
          .filter(kind -> kind != Artifact.class && !type.interfaced())
          .map(kind -> Reason.Declaration.of(KindIsInterface.class, type.display(),
              "%s is a %s, so it is an interface, never instantiated.", ExtendsAKind.noun(kind))
              .withFix(new Fix.Help("Make it an interface.")));
    }
  }

  /**
   * A distribution or a Collar kind names its identifier, such as
   * {@code acme:modded}.
   *
   * @param type the declared type
   */
  @Rule.After(KindIsInterface.class)
  record NamesIdentifier(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.annotation(Registered.class)
          .flatMap(registered -> ExtendsAKind.kind(type)
              .filter(kind -> kind != Artifact.class)
              .filter(kind -> !parses(registered.strings("value").stream().findFirst().orElse("")))
              .map(kind -> Reason.Declaration.of(NamesIdentifier.class, type.display(),
                  "%s is a %s, so it names its identifier rather than \"%s\".", ExtendsAKind.noun(kind),
                  registered.strings("value").stream().findFirst().orElse(""))
                  .withFix(new Fix.Write(String.format("@Registered(\"%s\")",
                      kind == Distribution.class ? "acme:modded" : "acme:world")))));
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
