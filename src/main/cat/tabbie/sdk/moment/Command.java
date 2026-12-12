package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Require;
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
@Ruled({Command.OnBundle.class, Command.PublicReturningBundle.class, Command.ArgumentsAreWords.class})
public @interface Command {

  /**
   * Returns the word the user calls it by.
   *
   * @return the word, or empty for the method's name in kebab case
   */
  String value() default "";

  /**
   * A command sits on a bundle, the record a parameter returns.
   *
   * @param type   the declared type
   * @param method the command
   */
  record OnBundle(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.record()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.displaced(OnBundle.class, type.display(method), "Command",
              "a bundle, the record a parameter returns"));
    }
  }

  /**
   * A command is public and returns the bundle it replaces.
   *
   * @param type   the declared type
   * @param method the command
   */
  @Require(OnBundle.class)
  record PublicReturningBundle(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return method.exposed() && method.returns().qualified().equals(type.qualified())
          ? Optional.empty()
          : Optional.of(Reason.Declaration.unfit(PublicReturningBundle.class, type.display(method),
              "Command", String.format("is public and returns the %s it replaces", type.name())));
    }
  }

  /**
   * Each argument of a command is a word: a string, a number, a boolean or
   * an enum, or a record of one of them; an {@code Optional} of one; or, last,
   * a {@code List} of them.
   *
   * @param type   the declared type
   * @param method the command
   */
  @Require(OnBundle.class)
  record ArgumentsAreWords(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Declaration.Use> arguments = method.arguments();
      for (int index = 0; index < arguments.size(); index++) {
        Declaration.Use argument = arguments.get(index);
        Optional<Declaration.Use> word = argument.is(Optional.class) || argument.is(List.class)
            && index == arguments.size() - 1
                ? argument.arguments().stream().findFirst()
                : Optional.of(argument);
        if (word.filter(each -> each.worded(true, true) && each.type().filter(Declaration.Type::record).isEmpty())
            .isEmpty()) {
          return Optional.of(Reason.Declaration.unkeepable(ArgumentsAreWords.class, String.format(
              "%s.%s's argument %d", type.display(), method.name(), index + 1), argument.type()
                  .map(Declaration.Type::name)
                  .orElse(argument.qualified())));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * No two of a type's parameters, inherited or its own, return the same
   * record with commands, since a command names the record it belongs to.
   * {@code @Parameter} names it, since it judges the type declaring them.
   *
   * @param type the declared type
   */
  @Require(Parameter.FileKeepsKeys.class)
  record RecordsUnique(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Parameter.Declared> declared = Parameter.Declared.declaredOn(type);
      if (declared.isEmpty()) {
        return Optional.empty();
      }
      Map<String, Parameter.Declared> inherited = new LinkedHashMap<>();
      Parameter.Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      Map<String, List<String>> bundles = new LinkedHashMap<>();
      Stream.concat(inherited.values().stream(), declared.stream()
          .filter(parameter -> !inherited.containsKey(parameter.name())))
          .filter(parameter -> parameter.type().type()
              .filter(each -> each.record() && each.methods().stream().anyMatch(method -> method.has(Command.class)))
              .isPresent())
          .forEach(parameter -> bundles.computeIfAbsent(parameter.type().qualified(), _ -> new ArrayList<>())
              .add(parameter.name()));
      return bundles.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> Reason.Declaration.of(RecordsUnique.class, type.display(), """
              %1$s declares two parameters of %2$s, %3$s and %4$s, so a command on %2$s couldn't tell which it \
              changes.""", entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), entry.getValue().get(0),
              entry.getValue().get(1))
              .withFix(new Fix.Help("Give each its own record type.")));
    }
  }
}
