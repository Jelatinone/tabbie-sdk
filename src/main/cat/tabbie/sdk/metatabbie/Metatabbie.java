package cat.tabbie.sdk.metatabbie;

import java.util.Locale;
import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * A record Tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. Its key is its owner's registered
 * identifier, a slash, and its own simple name in kebab case, such as
 * {@code acme:base/license-accepted}: its owner is the outermost
 * registered type around it, whose scope it shares. Where it is kept follows
 * from where it is declared: in a distribution, on the Coat; in a
 * {@link Coat} kind, on each of its layers;
 * marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed;
 * and marked {@link Home @Home}, in Home, once for every Cat. Code reads and
 * writes one through a {@link Document}.
 */
@Ruled(Metatabbie.HasKey.class)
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
   * What a declared type keeps on a Cat, worked out once by
   * {@link #of(Declaration.Type)}: a type keeps something when it is a record
   * Tabbie keeps, or declares {@link Parameter parameters}. Its key is its
   * owner's registered identifier, then, unless it is its own owner, a slash
   * and its simple name in kebab case; its owner is the outermost registered
   * type it is, or is written in. A redefinition's parameters are kept with
   * those of the type it redefines, under that type's key.
   *
   * @param metatabbie whether it is a record Tabbie keeps: a record
   *                   implementing {@link Metatabbie}
   * @param key        the key what it keeps is kept under, such as
   *                   {@code acme:base/settings}, or empty when it keeps
   *                   nothing, or no registered type is around it
   * @param place      where what it keeps is kept, or empty when it keeps
   *                   nothing
   * @param layer      the Coat kind on whose layers it is kept, one each, or
   *                   empty when it is kept with the Cat's own Coat, or
   *                   elsewhere
   * @param shared     whether its parameters are kept in the record of a type
   *                   it redefines, rather than in one of its own
   */
  record Retained(
      boolean metatabbie,
      @NonNull Optional<String> key,
      @NonNull Optional<Place> place,
      @NonNull Optional<Declaration.Type> layer,
      boolean shared) {

    /**
     * Where a record Tabbie keeps is kept, or a type's parameters.
     */
    public enum Place {

      /**
       * On a Coat: the Cat's own, for a record declared in a distribution or
       * the parameters of a distribution or of a shape of the Cat's; or each
       * layer's, for what a Coat kind, or a shape one per its layers, keeps.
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
     * Works out what a type keeps, once. What a record keeps is kept aside in
     * the Bed when it is {@code @Untracked}, and in Home when it is
     * {@code @Home}. Otherwise what a type keeps is kept on each layer of a
     * Coat kind when it, or the type whose parameters a redefinition shares,
     * is that kind, is declared in it, or is a shape one per its layers; and
     * on the Cat's own Coat when not.
     *
     * @param type the type, as a reader sees it
     * @return what it keeps
     */
    public static Retained of(@NonNull Declaration.Type type) {
      boolean metatabbie = type.record() && type.is(Metatabbie.class);
      if (!metatabbie && Parameter.Declared.declaredOn(type).isEmpty()) {
        return new Retained(false, Optional.empty(), Optional.empty(), Optional.empty(), false);
      }
      if (metatabbie && type.has(Untracked.class)) {
        return new Retained(true, key(type), Optional.of(Place.BED), Optional.empty(), false);
      }
      if (metatabbie && type.has(Home.class)) {
        return new Retained(true, key(type), Optional.of(Place.HOME), Optional.empty(), false);
      }
      Declaration.Type holder = metatabbie ? type : holder(type);
      Optional<Declaration.Type> layer = holder.is(Coat.class) && Layout.of(holder).kind().isEmpty()
          ? Optional.of(holder)
          : Layout.of(holder).layer();
      return new Retained(metatabbie, key(holder), Optional.of(Place.COAT), layer,
          !metatabbie && !holder.qualified().equals(type.qualified()));
    }

    /**
     * Whether it keeps something on a Cat.
     *
     * @return true when it is a record Tabbie keeps, or declares parameters
     */
    public boolean keeps() {
      return place.isPresent();
    }

    /**
     * Works out the key what a type holds is kept under, from its owner: the
     * outermost registered type it is, or is written in.
     *
     * @param holder the type holding what is kept
     * @return the key, or empty when no registered type is around it
     */
    private static Optional<String> key(Declaration.Type holder) {
      Optional<Declaration.Type> owner = Optional.empty();
      for (Optional<Declaration.Type> each = Optional.of(holder); each.isPresent(); each = each.get().enclosing()) {
        if (each.get().annotation(Registered.class).flatMap(registered -> registered.string("value")).isPresent()) {
          owner = each;
        }
      }
      return owner.map(found -> {
        String id = found.annotation(Registered.class).flatMap(registered -> registered.string("value")).orElseThrow();
        return found.qualified().equals(holder.qualified())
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
    private static Declaration.Type holder(Declaration.Type type) {
      return Layout.of(type).redefines().stream()
          .map(Layout::type)
          .filter(each -> !Parameter.Declared.declaredOn(each).isEmpty()
              || !Parameter.Declared.inheritedBy(each).isEmpty())
          .findFirst()
          .map(Retained::holder)
          .orElse(type);
    }
  }

  /**
   * A record Tabbie keeps has a key: a registered type around it, or itself.
   *
   * @param type     the declared type
   * @param retained what it keeps
   */
  record HasKey(@NonNull Declaration.Type type, @NonNull Retained retained) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return retained.metatabbie() && retained.key().isEmpty()
          ? Optional.of(Reason.Declaration.ownerless(HasKey.class, type.display()))
          : Optional.empty();
    }
  }

}
