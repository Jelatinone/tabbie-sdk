package cat.tabbie.sdk.moment;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AccessFlag;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Marks an annotation as a hook: run at a moment, beside a verb, such as
 * {@link cat.tabbie.sdk.distribution.Start.Before @Start.Before}, or after a
 * change, {@link Change.After @Change.After}, on a
 * registered type, a shape or a record. A hook returning nothing
 * acts, and one returning a {@link Verdict} is a guard, which allows what was
 * asked or refuses it with a reason. The rules read each hook's mark to check
 * its method, and the runner to call it. Only the SDK's own annotations are
 * hooks, since Tabbie runs only those.
 *
 * <p>
 * At one moment, hooks run by the {@code order} their marks give, lowest
 * first: every hook at one order finishes before any at a higher order
 * starts. Hooks at the same order may run at the same time, in no set order,
 * so none may depend on another at its order. The order spans the whole Cat:
 * the hooks of a distribution, of its shapes and of its patches share one
 * sequence. Every hook's mark declares {@code int order() default 1}.
 *
 * <p>
 * Every hook is handed its shapes and the records its code keeps. A moment
 * that hands over more says so with {@link #hands()}, as a change hands its
 * {@link Change}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
@Ruled({Hook.OnRegisteredShapeOrRecord.class, Hook.PublicOnRecord.class, Hook.ReturnsNothingOrVerdict.class,
    Hook.ArgumentsHandedOver.class, Hook.ReadsOwnShapesAndRecords.class, Hook.Guarded.class,
    Hook.GuardNotOverridden.class,
    Hook.OnlySdkMoments.class, Hook.OrderAtLeastOne.class, Hook.ReadsAfterWrite.class})
public @interface Hook {

  /**
   * Returns what the moment hands its hooks besides shapes and records.
   *
   * @return the types handed over, none by default
   */
  Class<?>[] hands() default {};

  /**
   * What a guard says: allowed, or refused with a reason. Before a start, a
   * refusal refuses the start; after it, a refusal breaks a promise the
   * rehearsal checks.
   */
  sealed interface Verdict permits Verdict.Allowed, Verdict.Refused {

    /**
     * Allows what was asked.
     *
     * @return the verdict
     */
    static Verdict allow() {
      return new Allowed();
    }

    /**
     * Refuses what was asked, saying why as a sentence.
     *
     * @param message   why, as a template {@link String#format} fills
     * @param arguments what fills the template, in order
     * @return the verdict, refused with a {@link Reason.Declined}
     */
    static Verdict refuse(@NonNull String message, @NonNull Object... arguments) {
      return new Refused(new Reason.Declined(String.format(message, arguments)));
    }

    /**
     * Refuses what was asked with a reason, such as one that may pass when
     * tried again.
     *
     * @param reason why
     * @return the verdict
     */
    static Verdict refuse(@NonNull Reason reason) {
      return new Refused(reason);
    }

    /**
     * Allows what was asked when a condition holds, and refuses it otherwise.
     *
     * @param holds     whether it holds
     * @param message   why it's refused, as a template {@link String#format}
     *                  fills
     * @param arguments what fills the template, in order
     * @return the verdict
     */
    static Verdict when(boolean holds, @NonNull String message, @NonNull Object... arguments) {
      return holds ? allow() : refuse(message, arguments);
    }

    /**
     * What was asked is allowed.
     */
    record Allowed() implements Verdict {
    }

    /**
     * What was asked is refused.
     *
     * @param reason why
     */
    record Refused(@NonNull Reason reason) implements Verdict {
    }
  }

  /**
   * A hook sits on a registered type, a shape or a record.
   */
  record OnRegisteredShapeOrRecord() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      boolean hooked = type.is(Shaped.Kind.class) || type.has(Registered.class) || type instanceof Type.Record;
      return method.marked(Hook.class).stream()
          .filter(hook -> !hooked)
          .findFirst()
          .map(hook -> Reason.Declaration.displaced(OnRegisteredShapeOrRecord.class, type.display(method),
              hook.display(), "a registered type, a shape or a record"));
    }
  }

  /**
   * A hook on a record is public, so Tabbie can call it.
   */
  @Require(OnRegisteredShapeOrRecord.class)
  record PublicOnRecord() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return method.marked(Hook.class).stream()
          .filter(hook -> type instanceof Type.Record && !method.flags().contains(AccessFlag.PUBLIC))
          .findFirst()
          .map(hook -> Reason.Declaration.of(PublicOnRecord.class, type.display(method),
              "%s has @%s, but isn't public, so Tabbie can't call it.", hook.display())
              .withFix(new Fix.Help("Make it public.")));
    }
  }

  /**
   * A hook is a default method, or an instance method on a record, returning
   * nothing, or a {@link Verdict} as a guard.
   */
  @Require(PublicOnRecord.class)
  record ReturnsNothingOrVerdict() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      // Tabbie calls a record's public instance method, and an interface's default method
      boolean placed = type instanceof Type.Record
          ? method.flags().contains(AccessFlag.PUBLIC) && !method.flags().contains(AccessFlag.STATIC)
          : method.defaulted();
      boolean returns = method.returns().is(void.class) || method.returns().is(Verdict.class);
      return method.marked(Hook.class).stream()
          .filter(hook -> !placed || !returns)
          .findFirst()
          .map(hook -> Reason.Declaration.unfit(ReturnsNothingOrVerdict.class, type.display(method),
              hook.display(), String.format("is %s returning nothing, or a Hook.Verdict as a guard",
                  type instanceof Type.Record ? "an instance method" : "a default method")));
    }
  }

  /**
   * Each argument of a hook is one Tabbie hands over: a shape, a record the
   * code keeps, as a {@code Metatabbie.Document} or an {@code Optional}, or
   * what the hook's moment {@link Hook#hands() hands} over. A verb's are
   * judged so by {@link Verb.ArgumentsHandedOver}.
   */
  @Require({OnRegisteredShapeOrRecord.class, PublicOnRecord.class})
  record ArgumentsHandedOver() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Method method ? judged(ArgumentsHandedOver.class, method) : Optional.empty();
    }

    /**
     * Judges each argument of a hook or verb, by whether Tabbie hands it
     * over.
     *
     * @param rule   the rule judging it, which a refusal names
     * @param method the hook or verb
     * @return the refusal of the first argument Tabbie can't hand over, or
     *         empty when it hands over each
     */
    public static Optional<Reason.Declaration> judged(@NonNull Class<? extends Rule<?>> rule,
        @NonNull Method method) {
      return method.arguments().stream()
          .filter(argument -> reached(argument).isEmpty() && !handed(method, argument))
          .findFirst()
          .map(argument -> Reason.Declaration.of(rule, method.display(),
              "%s takes a %s, which Tabbie can't hand over.", argument.type().map(Type::name)
                  .orElse(argument.qualified()))
              .withFix(new Fix.Help("""
                  Take a shape, or a record the code keeps, as a Metatabbie.Document or an Optional, and read \
                  parameters through this or a handle.""")));
    }

    /**
     * Whether an argument is one a method's moment hands over, as its mark's
     * {@link Hook#hands()} says.
     *
     * @param method   the method
     * @param argument the argument, as written
     * @return true when its moment hands it over
     */
    private static boolean handed(Method method, Use argument) {
      return method.marked(Hook.class).stream()
          .flatMap(mark -> mark.annotation(Hook.class).stream())
          .flatMap(hook -> hook.types("hands").stream())
          .anyMatch(handed -> argument.type().filter(each -> each.is(handed)).isPresent());
    }

    /**
     * Finds what an argument hands over: a shape, as written, or the record
     * a {@code Metatabbie.Document} or an {@code Optional} wraps.
     *
     * @param argument the argument, as written
     * @return the type handed over, or empty when it is none Tabbie hands
     *         over
     */
    public static Optional<Type> reached(@NonNull Use argument) {
      boolean wrapped = argument.is(Metatabbie.Document.class) || argument.is(Optional.class);
      Optional<Type> reached = wrapped
          ? argument.arguments().stream().findFirst().flatMap(Use::type)
          : argument.type();
      return reached.filter(each -> wrapped
          ? each instanceof Type.Record && each.is(Metatabbie.class)
          : each.is(Shaped.Kind.class));
    }
  }

  /**
   * A hook reads only its own type's shapes and records, and those of what
   * it extends. A verb's are judged so by
   * {@link Verb.ReadsOwnShapesAndRecords}.
   */
  @Require(ArgumentsHandedOver.class)
  record ReadsOwnShapesAndRecords() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Method method ? judged(ReadsOwnShapesAndRecords.class, method) : Optional.empty();
    }

    /**
     * Judges each argument of a hook or verb, by whether it reads its own
     * type's shapes and records, or those of what it extends.
     *
     * @param rule   the rule judging it, which a refusal names
     * @param method the hook or verb
     * @return the refusal of the first argument reading another type's, or
     *         empty when none does
     */
    public static Optional<Reason.Declaration> judged(@NonNull Class<? extends Rule<?>> rule,
        @NonNull Method method) {
      Optional<Type> type = method.parent().filter(Type.class::isInstance).map(Type.class::cast);
      return method.arguments().stream()
          .flatMap(argument -> ArgumentsHandedOver.reached(argument).stream())
          .filter(reached -> type.filter(each -> each.outermost().is(reached.outermost())).isEmpty())
          .findFirst()
          .map(reached -> Reason.Declaration.of(rule, method.display(),
              """
                  %1$s reads %2$s, which belongs to %3$s. A moment sees its own type's shapes and records, and \
                  those of what it extends.""", reached.display(), reached.outermost().display())
              .withFix(new Fix.Help(String.format("Extend %s, or remove it.", reached.outermost().display()))));
    }
  }

  /**
   * A guard: a hook returning a {@link Verdict}.
   *
   * @param about the method
   */
  record Guard(@NonNull Method about) implements Fact {
  }

  /**
   * Names the guard a hook is bound by: a guard, a hook returning a
   * {@link Verdict}, is bound by the guard it overrides, or else by itself; a
   * method overriding a guard without its moment takes the guard it
   * overrides.
   */
  record Guarded() implements Rule.Compile<Guard> {

    @Override
    public Outcome<Guard> process(@NonNull Element element) {
      if (!(element instanceof Method method) || method.marked(Hook.class).isEmpty()
          || !method.returns().is(Verdict.class)) {
        return Outcome.holds();
      }
      return Outcome.of(new Guard(method.overridden().stream()
          .filter(each -> !each.marked(Hook.class).isEmpty() && each.returns().is(Verdict.class))
          .findFirst()
          .orElse(method)));
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * A guard binds every type extending its own, so nothing overrides it.
   *
   * @param guard the guard the method is bound by
   */
  record GuardNotOverridden(@Require(Guarded.class) @NonNull Guard guard) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return guard.about().equals(element)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(GuardNotOverridden.class, element.display(),
              "%s overrides the guard %s, but a guard binds every type extending its own.", guard.about().display())
              .withFix(new Fix.Help("Remove the override, and change what it guards with a hook.")));
    }
  }

  /**
   * Tabbie runs only the SDK's own moments, so a module's annotation isn't
   * marked {@code @Hook} or {@code @Verb}.
   */
  record OnlySdkMoments() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return Stream.<Class<? extends Annotation>>of(Hook.class, Verb.class)
          .filter(mark -> !type.qualified().startsWith("cat.tabbie.sdk.") && type.has(mark))
          .findFirst()
          .map(mark -> Reason.Declaration.of(OnlySdkMoments.class, type.display(),
              "%s is marked @%s, but Tabbie runs only the SDK's own moments.", mark.getSimpleName())
              .withFix(new Fix.Help("Use one of the SDK's, such as @Start or @Start.Before.")));
    }
  }

  /**
   * A hook's order is 1 or more, and hooks at order 1 run first.
   */
  record OrderAtLeastOne() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return method.annotations().stream()
          .filter(written -> written.type().has(Hook.class) && order(written) < 1)
          .findFirst()
          .map(written -> Reason.Declaration.of(OrderAtLeastOne.class, type.display(method),
              "%s has @%s(order = %s), but orders start at 1.", written.type().display(), order(written))
              .withFix(new Fix.Help("Give it an order of 1 or more; hooks at order 1 run first.")));
    }

    /**
     * Reads a hook mark's order.
     *
     * @param written the mark, as written
     * @return its order, 1 when it gives none
     */
    static int order(@NonNull Values written) {
      return written.strings("order").stream().findFirst().map(Integer::parseInt).orElse(1);
    }
  }

  /**
   * A hook reading a record as an {@code Optional} runs after a hook of its
   * type writing it at the same moment, at a higher order, since hooks at one
   * order may run at the same time.
   */
  @Require(OrderAtLeastOne.class)
  record ReadsAfterWrite() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return method.annotations().stream()
          .filter(written -> written.type().has(Hook.class))
          .flatMap(written -> method.arguments().stream()
              .filter(argument -> argument.is(Optional.class))
              .flatMap(argument -> argument.arguments().stream().findFirst().stream())
              .flatMap(read -> type.methods().stream()
                  .filter(writer -> !writer.name().equals(method.name()) && writes(writer, written, read))
                  .findFirst()
                  .map(writer -> Reason.Declaration.of(ReadsAfterWrite.class, type.display(method), """
                      %s reads %s at order %s of @%s, where %s writes it, and hooks at one order may run at \
                      the same time.""", read.type().map(Type::name).orElse(read.qualified()),
                      OrderAtLeastOne.order(written), written.type().display(), type.display(writer))
                      .withFix(new Fix.Write(String.format("@%s(order = %d)", written.type().display(),
                          OrderAtLeastOne.order(written) + 1))))
                  .stream()))
          .findFirst();
    }

    /**
     * Whether a method writes a record at a hook's moment and order: it
     * carries the same mark at the same order, and takes the record as a
     * {@code Metatabbie.Document}.
     *
     * @param writer  the method
     * @param written the reader's mark, as written
     * @param read    the record read
     * @return true when it does
     */
    private static boolean writes(Method writer, Values written, Use read) {
      return writer.annotations().stream()
          .anyMatch(mark -> mark.type().qualified().equals(written.type().qualified())
              && OrderAtLeastOne.order(mark) == OrderAtLeastOne.order(written))
          && writer.arguments().stream()
              .anyMatch(argument -> argument.is(Metatabbie.Document.class) && argument.arguments().stream()
                  .anyMatch(each -> each.qualified().equals(read.qualified())));
    }
  }
}
