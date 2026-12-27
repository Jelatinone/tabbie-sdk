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

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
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
   */
  record OnBundle() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      return type instanceof Type.Record
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.displaced(OnBundle.class, type.display(method), "Command",
              "a bundle, the record a parameter returns"));
    }
  }

  /**
   * A command is public and returns the bundle it replaces.
   */
  @Require(OnBundle.class)
  record PublicReturningBundle() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      return method.modifiers().contains(Modifier.PUBLIC) && method.returns().qualified().equals(type.qualified())
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.unfit(PublicReturningBundle.class, type.display(method),
              "Command", String.format("is public and returns the %s it replaces", type.name())));
    }
  }

  /**
   * Each argument of a command is a word: a string, a number, a boolean or
   * an enum, or a record of one of them; an {@code Optional} of one; or, last,
   * a {@code List} of them.
   */
  @Require(OnBundle.class)
  record ArgumentsAreWords() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      List<Use> arguments = method.arguments();
      for (int index = 0; index < arguments.size(); index++) {
        Use argument = arguments.get(index);
        Optional<Use> word = argument instanceof Use.Declared declared && (declared.is(Optional.class)
            || declared.is(List.class) && index == arguments.size() - 1)
                ? declared.arguments().stream().findFirst()
                : Optional.of(argument);
        if (word.filter(each -> Parameter.Declared.worded(each, true, true)
            && !(each instanceof Use.Declared declared && declared.type() instanceof Type.Record))
            .isEmpty()) {
          return Outcome.refused(Reason.Declaration.unkeepable(ArgumentsAreWords.class, String.format(
              "%s.%s's argument %d", type.display(), method.name(), index + 1), argument.named()));
        }
      }
      return Outcome.holds();
    }
  }

  /**
   * No two of a type's parameters, inherited or its own, return the same
   * record with commands, since a command names the record it belongs to.
   * {@code @Parameter} names it, and it is refused at the parameter repeating
   * a record one before it returns.
   */
  @Require(Parameter.FileKeepsKeys.class)
  record RecordsUnique() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Outcome.holds();
      }
      Map<String, Parameter.Declared> inherited = new LinkedHashMap<>();
      Parameter.Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      if (inherited.containsKey(method.name())) {
        return Outcome.holds();
      }
      Map<String, List<String>> bundles = new LinkedHashMap<>();
      Stream.concat(inherited.values().stream(), Parameter.Declared.declaredOn(type).stream()
          .filter(parameter -> !inherited.containsKey(parameter.name())))
          .filter(parameter -> parameter.record()
              .filter(each -> each.methods().stream().anyMatch(command -> command.has(Command.class)))
              .isPresent())
          .forEach(parameter -> bundles.computeIfAbsent(parameter.type().qualified(), _ -> new ArrayList<>())
              .add(parameter.name()));
      return Outcome.Verdict.of(bundles.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1 && entry.getValue().get(1).equals(method.name()))
          .findFirst()
          .map(entry -> Reason.Declaration.of(RecordsUnique.class, type.display(), """
              %1$s declares two parameters of %2$s, %3$s and %4$s, so a command on %2$s couldn't tell which it \
              changes.""", entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), entry.getValue().get(0),
              entry.getValue().get(1))
              .withFix(new Fix.Help("Give each its own record type."))));
    }
  }
}
