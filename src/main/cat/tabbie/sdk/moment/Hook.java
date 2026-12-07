package cat.tabbie.sdk.moment;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * Marks an annotation as a hook: run beside a verb, such as
 * {@link cat.tabbie.sdk.distribution.Start.Before @Start.Before}, on a
 * distribution, a shape, a Collar kind or a record. A hook returning nothing
 * acts, and one returning a boolean is a guard, whose Javadoc is what Tabbie
 * says when it refuses. The rules read each hook's mark to check its method,
 * and the runner to call it. Only the SDK's own annotations are hooks, since
 * Tabbie runs only those.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
@Ruled({Hook.Displaced.class, Hook.Shy.class, Hook.Unfit.class, Hook.Unstated.class, Hook.Unbound.class,
    Hook.Snoop.class, Hook.Overridden.class, Hook.Imitated.class})
public @interface Hook {

  /**
   * A hook sits on a distribution, a shape, a Collar kind or a record.
   *
   * @param type   the declared type
   * @param method the hook's method
   * @param layout the type's layout
   */
  record Displaced(@NonNull Declaration.Type type, @NonNull Declaration.Method method, @NonNull Layout layout)
      implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean shape = layout.kind().isPresent();
      boolean hooked = shape || type.is(Distribution.class) || type.is(Collar.class) || type.record();
      return method.marked(Hook.class).stream()
          .filter(hook -> !hooked)
          .findFirst()
          .map(hook -> Reason.Declaration.displaced(Displaced.class, String.format("%s.%s", type.display(),
              method.name()), hook.display(), "a distribution, a shape, a Collar kind or a record"));
    }
  }

  /**
   * A hook on a record is public, so Tabbie can call it.
   *
   * @param type   the declared type
   * @param method the hook's method
   */
  @Rule.After(Displaced.class)
  record Shy(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return method.marked(Hook.class).stream()
          .filter(hook -> type.record() && !method.exposed())
          .findFirst()
          .map(hook -> Reason.Declaration.of(Shy.class, String.format("%s.%s", type.display(), method.name()),
              "%s has @%s, but isn't public, so Tabbie can't call it.", hook.display())
              .withFix(new Fix.Help("Make it public.")));
    }
  }

  /**
   * A hook is a default method, or an instance method on a record, returning
   * nothing, or a boolean as a guard.
   *
   * @param type   the declared type
   * @param method the hook's method
   */
  @Rule.After({Displaced.class, Shy.class})
  record Unfit(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean placed = type.record() ? method.instance() : method.defaulted();
      boolean returns = method.returns().is(void.class) || method.returns().is(boolean.class);
      return method.marked(Hook.class).stream()
          .filter(hook -> !placed || !returns)
          .findFirst()
          .map(hook -> Reason.Declaration.unfit(Unfit.class, String.format("%s.%s", type.display(), method.name()),
              hook.display(), String.format("is %s returning nothing, or a boolean as a guard",
                  type.record() ? "an instance method" : "a default method")));
    }
  }

  /**
   * A guard states, as its Javadoc, the promise it keeps, which is what
   * Tabbie says when it refuses.
   *
   * @param type   the declared type
   * @param method the hook's method
   */
  @Rule.After({Displaced.class, Shy.class, Unfit.class})
  record Unstated(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return !method.marked(Hook.class).isEmpty() && method.returns().is(boolean.class)
          && method.statement().isEmpty()
              ? Optional.of(Reason.Declaration.of(Unstated.class, String.format("%s.%s", type.display(),
                  method.name()), "%s is a guard, but has no Javadoc, which is what Tabbie says when it refuses.")
                  .withFix(new Fix.Help("Write the promise it keeps as its Javadoc.")))
              : Optional.empty();
    }
  }

  /**
   * Each argument of a verb or hook is one Tabbie hands over: a shape, an
   * outfit, or a record the code keeps, as a {@code Metatabbie.Document} or
   * an {@code Optional}.
   *
   * @param type     the declared type
   * @param method   the verb's or hook's method
   * @param argument one of its arguments, as written
   */
  @Rule.After({Displaced.class, Shy.class, Verb.Displaced.class})
  record Unbound(@NonNull Declaration.Type type, @NonNull Declaration.Method method,
      @NonNull Declaration.Use argument) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return reached(argument).isPresent()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(Unbound.class, String.format("%s.%s", type.display(), method.name()),
              "%s takes a %s, which Tabbie can't hand over.", argument.type().map(Declaration.Type::name)
                  .orElse(argument.qualified()))
              .withFix(new Fix.Help("""
                  Take a shape, an outfit, a record the code keeps, as a Metatabbie.Document or an Optional, and \
                  read parameters through this or a handle.""")));
    }

    /**
     * Finds what an argument hands over: a shape or an outfit, as written,
     * or the record a {@code Metatabbie.Document} or an {@code Optional}
     * wraps.
     *
     * @param argument the argument, as written
     * @return the type handed over, or empty when it is none Tabbie hands
     *         over
     */
    public static Optional<Declaration.Type> reached(@NonNull Declaration.Use argument) {
      boolean wrapped = argument.is(Metatabbie.Document.class) || argument.is(Optional.class);
      Optional<Declaration.Type> reached = wrapped
          ? argument.arguments().stream().findFirst().flatMap(Declaration.Use::type)
          : argument.type();
      return reached.filter(each -> wrapped
          ? each.record() && each.is(Metatabbie.class)
          : Layout.of(each).kind().isPresent() || each.is(Coat.Outfit.class));
    }
  }

  /**
   * A moment reads only its own type's shapes and records, and those of what
   * it extends.
   *
   * @param type     the declared type
   * @param method   the verb's or hook's method
   * @param argument one of its arguments, as written
   */
  @Rule.After(Unbound.class)
  record Snoop(@NonNull Declaration.Type type, @NonNull Declaration.Method method,
      @NonNull Declaration.Use argument) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return Unbound.reached(argument)
          .filter(reached -> !reached.is(Coat.Outfit.class) && !type.outermost().is(reached.outermost()))
          .map(reached -> Reason.Declaration.of(Snoop.class, String.format("%s.%s", type.display(), method.name()),
              """
                  %1$s reads %2$s, which belongs to %3$s. A moment sees its own type's shapes and records, and \
                  those of what it extends.""", reached.display(), reached.outermost().display())
              .withFix(new Fix.Help(String.format("Extend %s, or remove it.", reached.outermost().display()))));
    }
  }

  /**
   * A guard binds every type extending its own, so nothing overrides it.
   *
   * @param type the declared type
   */
  record Overridden(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Map.Entry<Declaration.Type, Declaration.Method>> guards = type.lineage().stream()
          .skip(1)
          .flatMap(each -> each.methods().stream()
              .filter(method -> !method.marked(Hook.class).isEmpty() && method.returns().is(boolean.class))
              .map(method -> Map.entry(each, method)))
          .toList();
      return type.methods().stream()
          .flatMap(method -> guards.stream()
              .filter(guard -> guard.getValue().name().equals(method.name())
                  && qualified(guard.getValue()).equals(qualified(method)))
              .findFirst()
              .map(guard -> Reason.Declaration.of(Overridden.class, String.format("%s.%s", type.display(),
                  method.name()), "%s overrides the guard %s, but a guard binds every type extending its own.",
                  String.format("%s.%s", guard.getKey().display(), guard.getValue().name()))
                  .withFix(new Fix.Help("Remove the override, and change what it guards with a hook.")))
              .stream())
          .findFirst();
    }

    /**
     * Names what a method takes, by canonical name.
     *
     * @param method the method
     * @return the names, in order
     */
    private static List<String> qualified(Declaration.Method method) {
      return method.arguments().stream().map(Declaration.Use::qualified).toList();
    }
  }

  /**
   * Tabbie runs only the SDK's own moments, so a module's annotation isn't
   * marked {@code @Hook} or {@code @Verb}.
   *
   * @param type the declared type
   */
  record Imitated(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return Stream.<Class<? extends Annotation>>of(Hook.class, Verb.class)
          .filter(mark -> !type.qualified().startsWith("cat.tabbie.sdk.") && type.has(mark))
          .findFirst()
          .map(mark -> Reason.Declaration.of(Imitated.class, type.display(),
              "%s is marked @%s, but Tabbie runs only the SDK's own moments.", mark.getSimpleName())
              .withFix(new Fix.Help("Use one of the SDK's, such as @Start or @Start.Before.")));
    }
  }

}
