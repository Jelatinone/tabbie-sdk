package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * Marks something the user calls by name, written with its project, as in
 * {@code tabbie:acme kick alex}. It sits on a public method of a
 * bundle, the record a {@link cat.tabbie.sdk.metatabbie.Parameter} returns,
 * and returns the bundle's replacement, which is kept as the parameter's
 * value: while the game runs, the parameter's change methods act on it, and
 * while it's stopped, the next start renders it. Its Javadoc is its help.
 *
 * <p>
 * Each of its arguments takes words: a string, a number, a boolean or an
 * enum, an {@code Optional} of one, which may be left out, or a {@code List}
 * of them, last, taking the rest. A single parameter needs no command, since
 * core sets any parameter by its key.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Ruled(Command.Check.class)
public @interface Command {

  /**
   * Returns the word the user calls it by.
   *
   * @return the word, or empty for the method's name in kebab case
   */
  String value() default "";

  /**
   * The rules of {@code @Command}: a command is a public method of a bundle
   * returning its replacement, each argument taking words.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return commands(declaration);
    }

    /**
     * A command is a public method of a bundle returning its replacement, each
     * argument taking words.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> commands(Declaration declaration) {
      Declaration.Type type = declaration.type();
      List<Reason.Declaration> refusals = new ArrayList<>();
      for (Declaration.Method method : type.methods()) {
        if (!method.has(Command.class)) {
          continue;
        }
        String at = String.format("%s.%s", type.display(), method.name());
        if (!type.record()) {
          refusals.add(new Reason.Declaration.Displaced(at, "Command", "a bundle, the record a parameter returns"));
          continue;
        }
        if (!method.exposed() || !method.returns().qualified().equals(type.qualified())) {
          refusals.add(new Reason.Declaration.Unfit(at, "Command", String.format(
              "is public and returns the %s it replaces", type.name())));
        }
        List<Declaration.Use> arguments = method.arguments();
        for (int index = 0; index < arguments.size(); index++) {
          Declaration.Use argument = arguments.get(index);
          boolean last = index == arguments.size() - 1;
          Optional<Declaration.Use> word = argument.is(Optional.class) || argument.is(List.class)
              && last
              ? argument.arguments().stream().findFirst()
              : Optional.of(argument);
          boolean worded = word.filter(each -> each.worded(true, true)
              && each.type().filter(Declaration.Type::record).isEmpty()).isPresent();
          if (!worded) {
            refusals.add(new Reason.Declaration.Unworded(String.format("%s's argument %d", at, index + 1),
                argument.type().map(Declaration.Type::name).orElse(argument.qualified()), false));
          }
        }
      }
      return refusals.stream();
    }
  }

}
