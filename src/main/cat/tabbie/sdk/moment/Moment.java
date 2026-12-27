package cat.tabbie.sdk.moment;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Requirable;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Something acting before and after a {@link Call}, which a type extends beside
 * what it acts for: a file written before a start and checked once the game
 * is up, as a {@link Shaped shape} extending {@code Moment<Start>}, or a
 * setting typed into the running game once users change it, as a
 * {@link Document document} extending {@code Moment<Change<V>>}. Core
 * implements it, so it is an interface, or a record whose values a Cat holds,
 * such as a {@link cat.tabbie.sdk.platform.Port Port}.
 *
 * <p>
 * At a call, every moment's {@link #before} runs, then each {@link At}, then
 * core acts, then every moment's {@link #after}. A {@code before} refuses by
 * throwing a {@link cat.tabbie.sdk.failure.Refusal Refusal}, where the call
 * says it may. What the call says of those taking it, it says with
 * {@link Ruled @Ruled}, whose rules run here, since this type's variable
 * carries {@code @Ruled}: a start's before runs with the plan, and a stop's
 * after however the game ends.
 *
 * <p>
 * What it needs it declares as a method without a body, naming its source
 * with {@link Require @Require}, and core answers it: a document's value or
 * its {@link Change}, a shape, or a rule's facts. {@code @Require} on such a
 * method puts it after its source's moments at the same call, and on the type
 * after each moment named. One with no registered type around it, such as
 * {@link cat.tabbie.sdk.metatabbie.Agreement Agreement}, is only for
 * extending.
 *
 * @param <Called> the call it acts before and after
 */
@Ruled({Moment.IsInterface.class, Moment.Takes.class, Moment.DoesSomething.class, Moment.NotOverridden.class,
    Moment.RequiresItsOwn.class, Moment.NeedsNamed.class})
public interface Moment<@Ruled Called extends Call> extends Requirable {

  /**
   * Acts before the call.
   *
   * @param call the call, as core hands it over
   * @throws IOException when it fails, or a
   *                     {@link cat.tabbie.sdk.failure.Refusal Refusal} to stop
   *                     the call, where the call says it may
   */
  default void before(@NonNull Called call) throws IOException {
  }

  /**
   * Acts after the call.
   *
   * @param call the call, as core carried it out
   * @throws IOException when it fails
   */
  default void after(@NonNull Called call) throws IOException {
  }

  /**
   * Whether a type is a moment: it extends this one.
   *
   * @param type the type
   * @return true when it does
   */
  static boolean declared(@NonNull Type type) {
    return type.is(Moment.class) && !type.isExactly(Moment.class);
  }

  /**
   * Whether a method is a moment's {@code before} or {@code after} with a
   * body.
   *
   * @param method the method
   * @return true when it is
   */
  static boolean acts(@NonNull Method method) {
    return method.modifiers().contains(Modifier.DEFAULT)
        && (method.name().equals("before") || method.name().equals("after"))
        && method.arguments().size() == 1 && declared(method.declaring());
  }

  /**
   * Whether a moment or an {@link At} is kept: a registered type is around it,
   * or is it. One that isn't is only for extending.
   *
   * @param type the moment or {@code At}
   * @return true when it is kept
   */
  static boolean kept(@NonNull Type type) {
    return type.around().stream().anyMatch(each -> each.has(Registered.class));
  }

  /**
   * Returns what a moment or an {@link At} leaves core to answer: each method
   * without a body, taking nothing, that it declares or inherits, but its
   * parameters and what core gives a document or a shape itself.
   *
   * @param type the moment or {@code At}
   * @return the methods, nearest first, each once by name
   */
  static List<Method> needs(@NonNull Type type) {
    Map<String, Method> nearest = new LinkedHashMap<>();
    type.lineage().stream()
        .flatMap(each -> each.methods().stream())
        .filter(method -> method.arguments().isEmpty())
        .forEach(method -> nearest.putIfAbsent(method.name(), method));
    return nearest.values().stream()
        .filter(method -> method.modifiers().contains(Modifier.ABSTRACT) && !method.has(Parameter.class))
        .filter(method -> !method.declaring().isExactly(Document.class)
            && !method.declaring().outermost().isExactly(Shaped.class))
        .toList();
  }

  /**
   * A moment or an {@link At}, and the call it takes, as the type gives
   * {@code Moment}'s or {@code At}'s variable. {@link Takes} and
   * {@link At.Takes} give one for each that takes a call, and each rule a
   * call names, such as {@link Planned}, gives one where it holds.
   *
   * @param about the moment or {@code At}
   * @param call  the call, such as {@code Start} or {@code Change<Level>}
   */
  record Taking(@NonNull Type about, @NonNull Use.Declared call) implements Fact {

    /**
     * Whether it takes a call.
     *
     * @param call the call
     * @return true when it does, whatever the call's type arguments
     */
    public boolean takes(@NonNull Class<? extends Call> call) {
      return this.call.is(call);
    }
  }

  /**
   * Gives the call each moment takes. A type passing {@code Moment}'s variable
   * on, as a generic one does, takes none until a type extending it gives one.
   */
  record Takes() implements Rule.Compile<Taking> {

    @Override
    public Outcome<Taking> process(@NonNull Element element) {
      return element instanceof Type type
          ? type.argument(Moment.class)
              .filter(Use.Declared.class::isInstance)
              .<Outcome<Taking>>map(call -> Outcome.of(new Taking(type, (Use.Declared) call)))
              .orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }

  /**
   * A rule a call names, saying something of each moment and {@link At}
   * taking it: it gives their {@link Taking} where it holds, for core to read.
   * At the call itself, nothing takes it, so it gives nothing.
   */
  interface Says extends Rule.Compile<Taking> {

    /**
     * Returns the call each moment takes.
     *
     * @return the facts
     */
    @NonNull
    Relation<Taking> moments();

    /**
     * Returns the call each {@code At} takes.
     *
     * @return the facts
     */
    @NonNull
    Relation<Taking> ats();

    /**
     * {@inheritDoc}
     *
     * @apiNote derived from {@link #moments()} and {@link #ats()}
     */
    @Override
    default Outcome<Taking> process(@NonNull Element element) {
      return moments().about(element)
          .or(() -> ats().about(element))
          .<Outcome<Taking>>map(Outcome::of)
          .orElseGet(Outcome::holds);
    }
  }

  /**
   * A moment's {@code before} at this call runs with the plan, as core works
   * out what the call does, so it may refuse before anything happens.
   *
   * @param moments the call each moment takes
   * @param ats     the call each {@code At} takes
   */
  record Planned(
      @Require(Takes.class) @NonNull Relation<Taking> moments,
      @Require(At.Takes.class) @NonNull Relation<Taking> ats) implements Says {
  }

  /**
   * A moment's {@code before} at this call may refuse it, by throwing a
   * {@link cat.tabbie.sdk.failure.Refusal Refusal}.
   *
   * @param moments the call each moment takes
   * @param ats     the call each {@code At} takes
   */
  record Refusable(
      @Require(Takes.class) @NonNull Relation<Taking> moments,
      @Require(At.Takes.class) @NonNull Relation<Taking> ats) implements Says {
  }

  /**
   * A moment's {@code after} at this call runs only while the game is up. A
   * call made while it isn't applies at the next start.
   *
   * @param moments the call each moment takes
   * @param ats     the call each {@code At} takes
   */
  record WhileUp(
      @Require(Takes.class) @NonNull Relation<Taking> moments,
      @Require(At.Takes.class) @NonNull Relation<Taking> ats) implements Says {
  }

  /**
   * A moment's {@code after} at this call runs however the game ended, a crash
   * included.
   *
   * @param moments the call each moment takes
   * @param ats     the call each {@code At} takes
   */
  record AnyEnd(
      @Require(Takes.class) @NonNull Relation<Taking> moments,
      @Require(At.Takes.class) @NonNull Relation<Taking> ats) implements Says {
  }

  /**
   * A moment or an {@link At} is an interface core implements, or a record
   * whose values a Cat holds, such as a
   * {@link cat.tabbie.sdk.platform.Port Port}.
   */
  record IsInterface() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && !(type instanceof Type.Interface || type instanceof Type.Record)
          ? Outcome.refused(Reason.Declaration.of(IsInterface.class, type.display(),
              "%s acts at a call, so it is an interface Tabbie implements, or a record a Cat holds.")
              .withFix(new Fix.Help("Make it an interface.")))
          : Outcome.holds();
    }
  }

  /**
   * A moment does something: it, or a moment it extends, has a
   * {@code before} or an {@code after}.
   */
  @Require(IsInterface.class)
  record DoesSomething() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && declared(type)
          && type.lineage().stream().flatMap(each -> each.methods().stream()).noneMatch(Moment::acts)
              ? Outcome.refused(Reason.Declaration.of(DoesSomething.class, type.display(),
                  "%s is a moment that does nothing: it has no before or after.")
                  .withFix(new Fix.Help("Override before or after.")))
              : Outcome.holds();
    }
  }

  /**
   * What a moment does stays as written: once a {@code before} or an
   * {@code after} has a body, nothing extending it overrides that. What may
   * change is what it calls, as an
   * {@link cat.tabbie.sdk.metatabbie.Agreement Agreement}'s question is.
   */
  @Require(IsInterface.class)
  record NotOverridden() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !declared(type)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(type.methods().stream()
          .filter(Moment::acts)
          .flatMap(method -> method.overridden().stream().filter(Moment::acts).findFirst()
              .map(overridden -> Reason.Declaration.of(NotOverridden.class, method.display(),
                  "%s overrides %s, which already acts.", overridden.display())
                  .withFix(new Fix.Help("Leave it as it is, and change what it calls, or nest a moment of its own.")))
              .stream())
          .findFirst());
    }
  }

  /**
   * What a moment or an {@link At} comes after, named with {@link Require}
   * on its type, is at the same call, so there is one order to take them in.
   */
  @Require(IsInterface.class)
  record RequiresItsOwn() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      for (Type required : Require.Required.by(type).first()) {
        for (java.lang.Class<?> generic : List.of(Moment.class, At.class)) {
          Optional<Use> mine = type.argument(generic).filter(Use.Declared.class::isInstance);
          Optional<Use> theirs = required.argument(generic).filter(Use.Declared.class::isInstance);
          if (mine.isPresent() && theirs.isPresent() && !mine.get().sameAs(theirs.get())) {
            return Outcome.refused(Reason.Declaration.of(RequiresItsOwn.class, type.display(),
                "%s is at %s, but requires %s, which is at %s.", mine.get().display(), required.display(),
                theirs.get().display())
                .withFix(new Fix.Help("Require only what is at the same call.")));
          }
        }
      }
      return Outcome.holds();
    }
  }

  /**
   * Each thing a kept moment or {@link At} leaves core to answer names its
   * source with {@link Require @Require}, so core knows what to hand over.
   */
  @Require(IsInterface.class)
  record NeedsNamed() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !kept(type)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(needs(type).stream()
          .filter(need -> !need.has(Require.class))
          .findFirst()
          .map(need -> Reason.Declaration.of(NeedsNamed.class, type.display(need),
              "%s has no body, so Tabbie answers it, but nothing names what it hands over.")
              .withFix(new Fix.Help("Name its source with @Require, such as a document, a shape or a rule."))));
    }
  }
}
