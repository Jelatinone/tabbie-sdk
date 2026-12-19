package cat.tabbie.sdk.metatabbie;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Claim;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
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
 * {@link Patch patch}, on each one the Cat holds;
 * marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed;
 * and marked {@link Home @Home}, in Home, once for every Cat. Code reads and
 * writes one through a {@link Document}.
 */
@Ruled({Metatabbie.HasKey.class, Metatabbie.Claims.class})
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
   * {@link #of(Type)}: a type keeps something when it is a record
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
   * @param patch      the patch it is kept on each one of, or empty when it
   *                   is kept with the Cat's own Coat, or elsewhere
   * @param shared     whether its parameters are kept in the record of a type
   *                   it redefines, rather than in one of its own
   */
  record Retained(
      boolean metatabbie,
      @NonNull Optional<String> key,
      @NonNull Optional<Place> place,
      @NonNull Optional<Type> patch,
      boolean shared) {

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
     * Works out what a type keeps, once. What a record keeps is kept aside in
     * the Bed when it is {@code @Untracked}, and in Home when it is
     * {@code @Home}. Otherwise what a type keeps is kept on each one a Cat
     * holds of a patch when it, or the type whose parameters a redefinition
     * shares, is that patch, is declared in it, or is a shape one per patch;
     * and on the Cat's own Coat when not.
     *
     * @param type the type, as a reader sees it
     * @return what it keeps
     */
    public static Retained of(@NonNull Type type) {
      boolean metatabbie = type instanceof Type.Record && type.is(Metatabbie.class);
      if (!metatabbie && Parameter.Declared.declaredOn(type).isEmpty()) {
        return new Retained(false, Optional.empty(), Optional.empty(), Optional.empty(), false);
      }
      if (metatabbie && type.has(Untracked.class)) {
        return new Retained(true, key(type), Optional.of(Place.BED), Optional.empty(), false);
      }
      if (metatabbie && type.has(Home.class)) {
        return new Retained(true, key(type), Optional.of(Place.HOME), Optional.empty(), false);
      }
      Type holder = metatabbie ? type : holder(type);
      Optional<Type> patch = holder.is(Patch.class) && Layout.of(holder).kind().isEmpty()
          ? Optional.of(holder)
          : Layout.of(holder).patch();
      return new Retained(metatabbie, key(holder), Optional.of(Place.COAT), patch,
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
    private static Optional<String> key(Type holder) {
      Optional<Type> owner = Optional.empty();
      for (Optional<Type> each = Optional.of(holder); each.isPresent(); each = each.get().outer()) {
        if (each.get().has(Registered.class)) {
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
    private static Type holder(Type type) {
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
   */
  record HasKey() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Retained retained = Retained.of(type);
      return retained.metatabbie() && retained.key().isEmpty()
          ? Optional.of(Reason.Declaration.ownerless(HasKey.class, type.display()))
          : Optional.empty();
    }
  }


  /**
   * Claims the key what a type keeps is kept under, as the registry loads
   * it: a record the code keeps, or, at each of its parameters, a type
   * declaring parameters, unless it shares the record of a type it
   * redefines. Each parameter claims the same key for its type.
   *
   * @param loaded the type, as loaded
   */
  record Claims(@NonNull Class<?> loaded) implements Rule.Runtime<Key> {

    @Override
    public Outcome<Key> process(@NonNull Element element) {
      Optional<Type> keeping = element instanceof Method method
          ? method.parent().filter(Type.class::isInstance).map(Type.class::cast)
          : Optional.of(element).filter(Type.class::isInstance).map(Type.class::cast);
      Optional<Retained> retained = keeping.map(Retained::of).filter(each -> !each.shared());
      return retained.flatMap(Retained::key)
          .<Outcome<Key>>map(key -> Outcome.of(new Key(key, loaded)))
          .orElseGet(Outcome::holds);
    }
  }

  /**
   * The key a type's record is kept under, claimed for that type: no two
   * modules keep records under one key.
   *
   * @param name the key, such as {@code acme:base/settings}
   * @param type the type keeping it
   */
  record Key(@NonNull String name, @NonNull Class<?> type) implements Claim {

    /**
     * Returns every record Tabbie keeps, by its key.
     *
     * @param registry the registry
     * @return each keeping type, as read, by the key it keeps under
     */
    public static Map<String, Type> records(@NonNull Registry registry) {
      Map<String, Type> found = new LinkedHashMap<>();
      registry.claimed(Key.class).forEach(each -> found.putIfAbsent(each.name(),
          registry.declarations().get(each.type())));
      return Collections.unmodifiableMap(found);
    }
  }
}
