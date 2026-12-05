package cat.tabbie.sdk.moment;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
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
@Ruled(Hook.Check.class)
public @interface Hook {

  /**
   * The rules of a hook: on a distribution, a shape, a Collar kind or a record,
   * the last public, void or a guard, each guard stated and never overridden;
   * every argument one Tabbie hands over, from the moment's own scope, for
   * verbs too; and only the SDK's own annotations marked as moments.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return Stream.concat(hooks(declaration), imitated(declaration, Hook.class));
    }

    /**
     * Hooks on a distribution, a shape, a Collar kind or a record, the last
     * public, void or a guard, each guard stated and never overridden, and
     * every argument one Tabbie hands over.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> hooks(Declaration declaration) {
      Declaration.Type type = declaration.type();
      String name = type.display();
      boolean shape = new Layout(declaration).kind().isPresent();
      boolean distribution = !shape && type.is(Distribution.class);
      boolean record = type.record();
      boolean hooked = shape || distribution || type.is(Collar.class) || record;
      List<Reason.Declaration> refusals = new ArrayList<>();
      for (Declaration.Method method : type.methods()) {
        String at = String.format("%s.%s", name, method.name());
        for (Declaration.Type hook : method.marked(Hook.class)) {
          if (!hooked) {
            refusals.add(new Reason.Declaration.Displaced(at, hook.display(),
                "a distribution, a shape, a Collar kind or a record"));
            continue;
          }
          if (record && !method.exposed()) {
            refusals.add(new Refusal.Shy(at, hook.display()));
            continue;
          }
          Declaration.Use returns = method.returns();
          boolean placed = record ? method.instance() : method.defaulted();
          if (!placed || !returns.is(void.class) && !returns.is(boolean.class)) {
            refusals.add(new Reason.Declaration.Unfit(at, hook.display(),
                String.format("is %s returning nothing, or a boolean as a guard",
                    record ? "an instance method" : "a default method")));
          } else if (returns.is(boolean.class) && method.statement().isEmpty()) {
            refusals.add(new Refusal.Unstated(at));
          }
          refusals.addAll(arguments(at, method, declaration));
        }
      }
      type.methods().forEach(method -> guards(type.supertypes()).stream()
          .filter(guard -> guard.method().name().equals(method.name())
              && qualified(guard.method().arguments()).equals(qualified(method.arguments())))
          .findFirst()
          .ifPresent(guard -> refusals.add(new Refusal.Overridden(String.format("%s.%s", name,
              method.name()), String.format("%s.%s", guard.owner().display(), guard.method().name())))));
      return refusals.stream();
    }

    /**
     * Each argument of a verb or hook is one Tabbie hands over: a shape, an
     * outfit, or a record the code keeps, as a {@code Metatabbie.Document} or
     * an {@code Optional}, from the moment's own scope.
     *
     * @param at          the method, as a refusal names it, such as
     *                    {@code Vanilla.start}
     * @param method      the verb's or hook's method
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    static List<Reason.Declaration> arguments(String at, Declaration.Method method, Declaration declaration) {
      List<Reason.Declaration> refusals = new ArrayList<>();
      for (Declaration.Use argument : method.arguments()) {
        boolean wrapped = argument.is(Metatabbie.Document.class) || argument.is(Optional.class);
        Optional<Declaration.Type> reached = wrapped
            ? argument.arguments().stream().findFirst().flatMap(Declaration.Use::type)
            : argument.type();
        boolean handed = reached.filter(each -> wrapped
            ? each.record() && each.is(Metatabbie.class)
            : Layout.of(each).kind().isPresent() || each.is(Coat.Outfit.class)).isPresent();
        if (!handed) {
          refusals.add(new Refusal.Unbound(at, argument.type().map(Declaration.Type::name)
              .orElse(argument.qualified())));
          continue;
        }
        if (reached.get().is(Coat.Outfit.class)) {
          continue;
        }
        Declaration.Type owner = reached.get().outermost();
        Declaration.Type own = declaration.type().outermost();
        if (!own.is(owner)) {
          refusals.add(new Refusal.Snoop(at, reached.get().display(), owner.display()));
        }
      }
      return refusals;
    }

    /**
     * Lists the guards the types given and every type they extend declare.
     *
     * @param types the types
     * @return the guards, empty when none declares one
     */
    private static List<Guard> guards(List<Declaration.Type> types) {
      List<Guard> found = new ArrayList<>();
      for (Declaration.Type each : types) {
        each.methods().stream()
            .filter(method -> !method.marked(Hook.class).isEmpty() && method.returns().is(boolean.class))
            .forEach(method -> found.add(new Guard(each, method)));
        found.addAll(guards(each.supertypes()));
      }
      return found;
    }

    /**
     * Names the types of a method's arguments.
     *
     * @param arguments the arguments, as written
     * @return their types' canonical names, in order
     */
    private static List<String> qualified(List<Declaration.Use> arguments) {
      return arguments.stream().map(Declaration.Use::qualified).toList();
    }

    /**
     * A guard, with the type declaring it.
     *
     * @param owner  the type declaring it
     * @param method the guard
     */
    private record Guard(Declaration.Type owner, Declaration.Method method) {
    }

    /**
     * Refuses an annotation outside the SDK marked as a verb or a hook, since
     * Tabbie runs only the SDK's own moments.
     *
     * @param declaration the declaration
     * @param mark        the mark it is checked for, {@code Verb} or
     *                    {@code Hook}
     * @return the refusal, empty when it is no such annotation
     */
    static Stream<Reason.Declaration> imitated(Declaration declaration, Class<? extends Annotation> mark) {
      Declaration.Type type = declaration.type();
      return type.qualified().startsWith("cat.tabbie.sdk.") || !type.has(mark)
          ? Stream.empty()
          : Stream.of(new Refusal.Imitated(type.display(), mark.getSimpleName()));
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * A hook on a record that isn't public, so Tabbie can't call it.
     *
     * @param declaration the hook, within its type
     * @param hook        the hook's annotation, without its {@code @}
     */
    record Shy(@NonNull String declaration, @NonNull String hook) implements Refusal {

      @Override
      public String message() {
        return String.format("%s has @%s, but isn't public, so Tabbie can't call it. Make it public.", declaration,
            hook);
      }
    }

    /**
     * A guard with no Javadoc, though its Javadoc is what Tabbie says when it
     * refuses.
     *
     * @param declaration the guard, within its type
     */
    record Unstated(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s is a guard, but has no Javadoc, which is what Tabbie says when it refuses. Write the promise it \
            keeps as its Javadoc.""", declaration);
      }
    }

    /**
     * An override of a guard, though a guard binds every type extending its
     * own.
     *
     * @param declaration the override, within its type
     * @param guard       the guard it overrides, within its type
     */
    record Overridden(@NonNull String declaration, @NonNull String guard) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s overrides the guard %s, but a guard binds every type extending its own. Remove the override, and \
            change what it guards with a hook.""", declaration, guard);
      }
    }

    /**
     * A moment taking an argument Tabbie can't hand over.
     *
     * @param declaration the moment, within its type
     * @param type        the argument's type
     */
    record Unbound(@NonNull String declaration, @NonNull String type) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s takes a %s, which Tabbie can't hand over. Take a shape, an outfit, a record the code keeps, as a \
            Metatabbie.Document or an Optional, and read parameters through this or a handle.""", declaration,
            type);
      }
    }

    /**
     * A moment reaching a shape or record outside its scope: its own type's,
     * and those of what its type extends.
     *
     * @param declaration the moment, within its type
     * @param reads       the shape or record it reaches
     * @param owner       the type that one belongs to
     */
    record Snoop(@NonNull String declaration, @NonNull String reads, @NonNull String owner) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s reads %s, which belongs to %s. A moment sees its own type's shapes and records, and those of what \
            it extends. Extend %s, or remove it.""", declaration, reads, owner, owner);
      }
    }

    /**
     * An annotation outside the SDK marked as a verb or a hook, though Tabbie
     * runs only the SDK's own moments.
     *
     * @param declaration the annotation
     * @param mark        its mark, {@code Verb} or {@code Hook}
     */
    record Imitated(@NonNull String declaration, @NonNull String mark) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s is marked @%s, but Tabbie runs only the SDK's own moments. Use one of the SDK's, such as @Start \
            or @Start.Before.""", declaration, mark);
      }
    }

  }

}
