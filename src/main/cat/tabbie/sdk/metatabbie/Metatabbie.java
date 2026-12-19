package cat.tabbie.sdk.metatabbie;

import java.util.Locale;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Perpatch;
import cat.tabbie.sdk.shape.Redefined;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * A record Tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. Its key is its owner's registered
 * identifier, a slash, and its own simple name in kebab case, such as
 * {@code acme:base/license-accepted}: its owner is the outermost
 * registered type around it, whose scope it shares. Where it is kept follows
 * from where it is declared: in a distribution, on the Coat; in a
 * {@link Patch patch}, on each one the Cat holds;
 * marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed;
 * and marked {@link Home @Home}, in Home, once for every Cat. Code reads and
 * writes one through a {@link Document}.
 */
@Ruled({Metatabbie.Retains.class, Metatabbie.HasKey.class, Metatabbie.KeptOnce.class})
public interface Metatabbie {

  /**
   * The handle a moment reads and writes a record the code keeps through, as an
   * argument such as {@code Metatabbie.Document<LicenseAccepted> accepted}. A
   * moment that only reads one takes it as an {@code Optional} instead. What it
   * puts is kept only when the whole moment succeeds.
   *
   * @param <Kept> the record
   */
  interface Document<Kept extends Metatabbie> {

    /**
     * Returns the record as kept, with what this moment put.
     *
     * @return the record, or empty when none is kept yet
     */
    @NonNull
    Optional<Kept> get();

    /**
     * Keeps a record, replacing the one kept before.
     *
     * @param kept the record
     */
    void put(@NonNull Kept kept);
  }

  /**
   * What a declared type keeps on a Cat. A type keeps something when it is a
   * record Tabbie keeps, or declares {@link Parameter parameters}. Its key is
   * its owner's registered identifier, then, unless it is its own owner, a
   * slash and its simple name in kebab case; its owner is the outermost
   * registered type it is, or is written in. A redefinition's parameters are
   * kept with those of the type it redefines, under that type's key.
   *
   * @param about      the type
   * @param metatabbie whether it is a record Tabbie keeps: a record
   *                   implementing {@link Metatabbie}
   * @param key        the key what it keeps is kept under, such as
   *                   {@code acme:base/settings}, or empty when no
   *                   registered type is around it
   * @param place      where what it keeps is kept
   * @param patch      the patch it is kept on each one of, or empty when it
   *                   is kept with the Cat's own Coat, or elsewhere
   * @param shared     whether its parameters are kept in the record of a type
   *                   it redefines, rather than in one of its own
   */
  record Retained(
      @NonNull Type about,
      boolean metatabbie,
      @NonNull Optional<String> key,
      @NonNull Place place,
      @NonNull Optional<Type> patch,
      boolean shared) implements Fact {

    /**
     * Where a record Tabbie keeps is kept, or a type's parameters.
     */
    public enum Place {

      /**
       * On a Coat: the Cat's own, for a record declared in a distribution or
       * the parameters of a distribution or of a shape of the Cat's; or each
       * patch's, for what a patch, or a shape one per patch, keeps.
       */
      COAT,

      /**
       * Aside, in the Bed: a record marked {@code @Untracked}.
       */
      BED,

      /**
       * In Home, once for every Cat: a record marked {@code @Home}.
       */
      HOME
    }

    /**
     * Works out what a type keeps. What a record keeps is kept aside in
     * the Bed when it is {@code @Untracked}, and in Home when it is
     * {@code @Home}. Otherwise what a type keeps is kept on each one a Cat
     * holds of a patch when it, or the type whose parameters a redefinition
     * shares, is that patch, is declared in it, or is a shape one per patch;
     * and on the Cat's own Coat when not.
     *
     * @param type the type, as a reader sees it
     * @return what it keeps, or empty when it keeps nothing
     */
    public static Optional<Retained> of(@NonNull Type type) {
      boolean metatabbie = type instanceof Type.Record && type.is(Metatabbie.class);
      if (!metatabbie && Parameter.Declared.declaredOn(type).isEmpty()) {
        return Optional.empty();
      }
      if (metatabbie && (type.has(Untracked.class) || type.has(Home.class))) {
        return Optional.of(new Retained(type, true, key(type), type.has(Untracked.class) ? Place.BED : Place.HOME,
            Optional.empty(), false));
      }
      Type holder = metatabbie ? type : holder(type);
      Optional<Type> patch = holder.is(Patch.class) && !holder.is(Shaped.Kind.class)
          ? Optional.of(holder)
          : Perpatch.of(holder).map(Perpatch::patch);
      return Optional.of(new Retained(type, metatabbie, key(holder), Place.COAT, patch, !holder.equals(type)));
    }

    /**
     * Works out the key what a type holds is kept under, from its owner: the
     * outermost registered type it is, or is written in.
     *
     * @param holder the type holding what is kept
     * @return the key, or empty when no registered type is around it
     */
    private static Optional<String> key(Type holder) {
      return holder.around().reversed().stream().filter(each -> each.has(Registered.class)).findFirst().map(found -> {
        String id = found.annotation(Registered.class).flatMap(registered -> registered.string("value")).orElseThrow();
        return found.equals(holder)
            ? id
            : String.format("%s/%s", id, holder.name()
                .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
                .toLowerCase(Locale.ROOT));
      });
    }

    /**
     * Returns the type whose record a type's parameters are kept in: for a
     * redefinition, that of the type it redefines that declares or inherits
     * parameters, and otherwise itself.
     *
     * @param type the type
     * @return the type holding its parameters
     */
    private static Type holder(Type type) {
      return Redefined.of(type).stream()
          .flatMap(redefined -> redefined.shapes().stream())
          .filter(each -> !Parameter.Declared.declaredOn(each).isEmpty()
              || !Parameter.Declared.inheritedBy(each).isEmpty())
          .findFirst()
          .map(Retained::holder)
          .orElse(type);
    }
  }

  /**
   * Gives what a type keeps: a record Tabbie keeps, or the type whose
   * parameter this runs at.
   */
  record Retains() implements Rule.Compile<Retained> {

    @Override
    public Outcome<Retained> process(@NonNull Element element) {
      return element.around().stream()
          .findFirst()
          .flatMap(Retained::of)
          .<Outcome<Retained>>map(Outcome::of)
          .orElseGet(Outcome::holds);
    }
  }

  /**
   * A record Tabbie keeps has a key: a registered type around it, or itself.
   *
   * @param retained what the type keeps
   */
  record HasKey(@Require(Retains.class) @NonNull Retained retained) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return retained.metatabbie() && retained.key().isEmpty()
          ? Optional.of(Reason.Declaration.ownerless(HasKey.class, element.display()))
          : Optional.empty();
    }
  }

  /**
   * No two types keep a record under one key, but a redefinition, which
   * shares the record of the type it redefines: while a module compiles, no
   * two of its own, and once loaded, no two of any module's.
   *
   * @param retained what the type keeps
   * @param every    what every type keeps
   */
  record KeptOnce(
      @Require(Retains.class) @NonNull Retained retained,
      @Require(Retains.class) @NonNull Relation<Retained> every) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return every.stream()
          .filter(other -> !other.about().equals(retained.about()) && !other.shared() && !retained.shared())
          .filter(other -> other.key().isPresent() && other.key().equals(retained.key()))
          .findFirst()
          .map(other -> Reason.Declaration.of(KeptOnce.class, retained.about().display(),
              "%1$s keeps a record under %2$s, and so does %3$s.", retained.key().orElseThrow(),
              other.about().display())
              .withFix(new Fix.Help("Rename one, or register it by another identifier.")));
    }
  }
}
