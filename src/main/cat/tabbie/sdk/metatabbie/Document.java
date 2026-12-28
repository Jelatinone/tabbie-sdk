package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Requirable;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Perpatch;
import cat.tabbie.sdk.shape.Redefined;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Something tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. It is declared as an interface
 * extending this one with what it holds, whose {@link #get()} gives what it
 * holds until something is kept:
 *
 * <pre>{@code
 * @Home
 * interface LicenseAccepted extends Document<Optional<Instant>> {
 *
 *   @Override
 *   default Optional<Instant> get() {
 *     return Optional.empty();
 *   }
 * }
 * }</pre>
 *
 * <p>
 * Its key is its owner's registered identifier, a slash, and its own simple
 * name in kebab case, such as {@code acme:base/license-accepted}: its owner is
 * the outermost registered type around it. A place says where it is kept:
 * {@link Home @Home}, {@link Coat @Coat} or {@link Bed @Bed}. Without one it is
 * kept where it is declared: in a distribution, on the Coat; in a
 * {@link Patch patch}, on each one the Cat holds. One with no registered type
 * around it, such as {@link Agreement}, is only for extending, and isn't kept.
 *
 * <p>
 * Marked {@link Parameter @Parameter}, it is a value users set: it is kept with
 * the parameters of the type around it, under the parameter's key, and says
 * no place. A type extending it and
 * {@code Moment<Change<V>>} acts when users change it, such as by typing the
 * new value into the running game; its default stays the document's own.
 *
 * <p>
 * A moment asks for the document's value with a method without a body naming
 * it with {@link Require @Require}, and core gives it: what it reads includes
 * what the moment has put, and what it puts is kept only when the whole moment
 * succeeds. In a patch, it is that of the patch in use.
 *
 * @param <Value> what it holds
 */
@Ruled({Document.IsInterface.class, Document.NamesItsValue.class, Document.HasDefault.class,
    Document.Retains.class, Document.KeptOnce.class, Require.SameKind.class, Document.DefaultNotOverridden.class})
public interface Document<Value> extends Requirable {

  /**
   * Returns what is kept. The body a document gives it is what it holds until
   * something is, so what may be absent says so in its type.
   *
   * @return the value
   */
  @NonNull
  Value get();

  /**
   * Keeps a value, replacing the one kept before.
   *
   * @param value the value
   */
  void put(@NonNull Value value);

  /**
   * Whether a type is a document: it extends this one.
   *
   * @param type the type
   * @return true when it does
   */
  static boolean declared(@NonNull Type type) {
    return type.is(Document.class) && !type.isExactly(Document.class);
  }

  /**
   * What a declared type keeps on a Cat: what a document holds, or the values
   * of the {@link Parameter parameters} it declares. Its key is its owner's
   * registered identifier, then, unless it is its own owner, a slash and its
   * simple name in kebab case; its owner is the outermost registered type it
   * is, or is written in. A redefinition's parameters are kept with those of
   * the type it redefines, under that type's key, and a type adding to a
   * document is kept as that document.
   *
   * @param about  the type
   * @param key    the key what it keeps is kept under, such as
   *               {@code acme:base/settings}, or empty when no registered type
   *               is around it
   * @param place  where what it keeps is kept
   * @param patch  the patch it is kept on each one of, or empty when it is
   *               kept once for the Cat, or elsewhere
   * @param shared whether what it keeps is kept with that of a type it
   *               redefines or adds to, rather than on its own
   */
  record Retained(
      @NonNull Type about,
      @NonNull Optional<String> key,
      @NonNull Place place,
      @NonNull Optional<Type> patch,
      boolean shared) implements Fact {

    /**
     * Where a document is kept, or a type's parameters.
     */
    public enum Place {

      /**
       * On a Coat: the Cat's own, or each patch's, for what a patch, or a
       * shape one per patch, keeps.
       */
      COAT,

      /**
       * Aside, in the Bed: a document marked {@code @Bed}.
       */
      BED,

      /**
       * In Home, once for every Cat: a document marked {@code @Home}.
       */
      HOME
    }

    /**
     * Works out what a type keeps, and where. A parameter's document is kept
     * with the type around it, and one with no registered type around it is
     * only for extending, so it isn't kept. A document is kept where its place
     * says. Otherwise what a type keeps is kept on each one a Cat holds
     * of a patch when it, or the type whose parameters a redefinition shares,
     * is that patch, is declared in it, or is a shape one per patch; and on
     * the Cat's own Coat when not.
     *
     * @param type the type
     * @return what it keeps, or empty when it keeps nothing, or is only for
     *         extending
     */
    public static Optional<Retained> of(@NonNull Type type) {
      if (declared(type) && type.has(Parameter.class)) {
        return type.outer().flatMap(Retained::of);
      }
      Optional<Retained> added = added(type);
      if (added.isPresent()) {
        return added;
      }
      if (!declared(type) && Parameter.Declared.declaredOn(type).isEmpty() || declared(type) && key(type).isEmpty()) {
        return Optional.empty();
      }
      if (type.has(Home.class) || type.has(Bed.class) || type.has(Coat.class)) {
        return Optional.of(new Retained(type, key(type), type.has(Home.class) ? Place.HOME
            : type.has(Bed.class) ? Place.BED : Place.COAT, Optional.empty(), false));
      }
      Type holder = declared(type) ? type : holder(type);
      return Optional.of(new Retained(type, key(holder), Place.COAT, patch(holder), !holder.equals(type)));
    }

    /**
     * Finds the patch something declared in a type is kept on each one of,
     * when nothing says otherwise.
     *
     * @param type the type
     * @return the patch it is, is declared in, or is one per, or empty when it
     *         is the Cat's
     */
    static Optional<Type> patch(@NonNull Type type) {
      return type.is(Patch.class) && !type.is(Shaped.Place.class)
          ? Optional.of(type)
          : Perpatch.of(type).map(Perpatch::patch);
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
     * Returns the type whose parameters a type's are kept with: for a
     * redefinition, that of the type it redefines that declares or inherits
     * parameters, and otherwise itself.
     *
     * @param type the type
     * @return the type holding its parameters
     */
    /**
     * Finds how a type adding to a kept document is kept: as that document,
     * under its key, since it is the same document with more behaviour,
     * such as a moment typing its changes. A type naming a place or a
     * parameter of its own adds to none.
     *
     * @param type the type
     * @return how it is kept, shared with the document it adds to, or empty
     *         when it adds to none
     */
    private static Optional<Retained> added(Type type) {
      if (!declared(type) || type.has(Parameter.class) || type.has(Home.class) || type.has(Bed.class)
          || type.has(Coat.class)) {
        return Optional.empty();
      }
      return type.supertypes().stream()
          .filter(Document::declared)
          .flatMap(each -> of(each).stream())
          .findFirst()
          .map(each -> new Retained(type, each.key(), each.place(), each.patch(), true));
    }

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
   * A document is an interface, since core gives its {@code get} and
   * {@code put}.
   */
  record IsInterface() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type.Interface
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.of(IsInterface.class, element.display(),
              "%s is a document, so it is an interface, which Tabbie implements.")
              .withFix(new Fix.Help("Make it an interface, holding a record as its value if it needs one.")));
    }
  }

  /**
   * A document says what it holds: it extends {@code Document} of something.
   */
  @Require(IsInterface.class)
  record NamesItsValue() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && declared(type) && type.lineage().stream()
          .flatMap(each -> each.extended().stream())
          .anyMatch(use -> use.is(Document.class) && use.arguments().isEmpty())
              ? Outcome.refused(Reason.Declaration.of(NamesItsValue.class, type.display(),
                  "%s is a document, but doesn't say what it holds.")
                  .withFix(new Fix.Help("Extend Document of its value, such as Document<Optional<Instant>>.")))
              : Outcome.holds();
    }
  }

  /**
   * A document says what it holds until something is kept: its nearest
   * {@code get()}, its own or that of a document it extends, has a body.
   */
  @Require(IsInterface.class)
  record HasDefault() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && declared(type) && type.lineage().stream()
          .flatMap(each -> each.methods().stream())
          .filter(HasDefault::gets)
          .findFirst()
          .filter(method -> method.modifiers().contains(Modifier.DEFAULT))
          .isEmpty()
              ? Outcome.refused(Reason.Declaration.of(HasDefault.class, type.display(),
                  "%s is a document that doesn't say what it holds until something is kept.")
                  .withFix(new Fix.Help("Give get() a default body, such as one returning Optional.empty().")))
              : Outcome.holds();
    }

    /**
     * Whether a method is a document's {@code get()}: the one this interface
     * declares, or one overriding it.
     *
     * @param method the method
     * @return true when it is
     */
    private static boolean gets(Method method) {
      return method.arguments().isEmpty() && Stream.concat(Stream.of(method), method.overridden().stream())
          .anyMatch(each -> each.declaring().isExactly(Document.class));
    }
  }

  /**
   * Gives what a type keeps: a document, or the type whose parameter this runs
   * at.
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
   * No two types keep what they keep under one key, but a redefinition, which
   * shares that of the type it redefines: while a module compiles, no two of
   * its own, and once loaded, no two of any module's.
   *
   * @param retained what each type keeps
   */
  @Require(Retains.class)
  record KeptOnce(@Require(Retains.class) @NonNull Relation<Retained> retained) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(retained.about(element)
          .filter(mine -> !mine.shared())
          .flatMap(mine -> retained
              .filter(other -> !other.about().equals(mine.about()) && !other.shared() && other.key().isPresent()
                  && other.key().equals(mine.key()))
              .findFirst()
              .map(other -> Reason.Declaration.of(KeptOnce.class, mine.about().display(),
                  "%1$s is kept under %2$s, and so is %3$s.", mine.key().orElseThrow(), other.about().display())
                  .withFix(new Fix.Help("Rename one, or register it by another identifier.")))));
    }
  }

  /**
   * A parameter's default is what its own {@code get()} says: a type extending
   * its document, such as a moment typing its changes, doesn't override it.
   */
  record DefaultNotOverridden() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !declared(type) || type.has(Parameter.class)
          || type.methods().stream().noneMatch(method -> method.name().equals("get") && method.arguments().isEmpty())) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(type.lineage().stream()
          .skip(1)
          .filter(each -> declared(each) && each.has(Parameter.class))
          .findFirst()
          .map(extended -> Reason.Declaration.of(DefaultNotOverridden.class, type.display(),
              "%s overrides the default of %s, a parameter, whose default is changed nowhere but its own get().",
              extended.display())
              .withFix(new Fix.Help(String.format("Change the default in %s, or declare a parameter of its own.",
                  extended.display())))));
    }
  }

  /**
   * A place sits on a document, since nothing else is kept by its type.
   */
  record Placed() implements Rule.Compile.Check {

    /**
     * The places a document can say it is kept in.
     */
    private static final List<Class<? extends Annotation>> PLACES = List.of(Home.class, Coat.class, Bed.class);

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && !declared(type)
          ? Outcome.Verdict.of(written(type)
              .findFirst()
              .map(place -> Reason.Declaration.displaced(Placed.class, type.display(), place.getSimpleName(),
                  "a document")))
          : Outcome.holds();
    }

    /**
     * Streams the places written on a type.
     *
     * @param type the type
     * @return the places, none when it says none
     */
    static Stream<Class<? extends Annotation>> written(@NonNull Type type) {
      return PLACES.stream().filter(type::has);
    }
  }

  /**
   * A document is kept in one place.
   */
  @Require(Placed.class)
  record OnePlace() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      List<String> places = element instanceof Type type
          ? Placed.written(type).<String>map(Class::getSimpleName).toList()
          : List.of();
      return places.size() > 1
          ? Outcome.refused(Reason.Declaration.contradicting(OnePlace.class, element.display(), places.get(0),
              places.get(1)))
          : Outcome.holds();
    }
  }
}
