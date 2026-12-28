package cat.tabbie.sdk.moment;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Something users run, changing the parameter document it is nested in: a
 * record of the words they give, such as {@code Op(String player)}. It is
 * {@link Registered registered}, and users call it by that identifier, as in
 * {@code tabbie minecraft-java:op alex}, so its name is canonical, stays as it
 * is when the record is renamed, and is listed with what its module adds.
 * Core makes the record from the words, hands each to the bounds written on
 * its component as a {@link Word}, runs it on what the document holds, and
 * keeps what it returns: a change of the document, so each
 * {@link Moment moment} at that change acts on it. {@link Help @Help} on the
 * record and on each component says what it and each word do. Its rules,
 * beside it here, run at every type implementing it.
 *
 * @param <Value> what its document holds
 */
@Ruled({Command.InItsDocument.class, Command.IsRegistered.class, Command.ComponentsAreWords.class})
public interface Command<Value> {

  /**
   * Runs the command on what its document holds.
   *
   * @param value what the document holds
   * @return what it holds once the command has run, the value itself when
   *         nothing changes
   */
  @NonNull
  Value run(@NonNull Value value);

  /**
   * A word users give a command, about to be given to its component: the
   * {@link Given} a bound on the component judges.
   *
   * @param <Value> the word's type, as read
   * @param about   the component
   * @param value   the word, as read
   */
  record Word<Value>(@NonNull Element about, @NonNull Value value) implements Given<Value> {
  }

  /**
   * A command is a record nested in the parameter document it changes, and
   * runs on what that document holds.
   */
  record InItsDocument() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || type.isExactly(Command.class)) {
        return Outcome.holds();
      }
      if (!(type instanceof Type.Record)) {
        return Outcome.refused(Reason.Declaration.of(InItsDocument.class, type.display(),
            "%s is a command, so it is a record of the words users give.")
            .withFix(new Fix.Help("Make it a record.")));
      }
      Optional<Type> document = type.outer().filter(Document::declared).filter(outer -> outer.has(Parameter.class));
      if (document.isEmpty()) {
        return Outcome.refused(Reason.Declaration.of(InItsDocument.class, type.display(),
            "%s is a command, so it is nested in the parameter document it changes.")
            .withFix(new Fix.Help("Nest it in a Document carrying @Parameter.")));
      }
      Optional<Use> runs = type.argument(Command.class);
      Optional<Use> holds = document.get().argument(Document.class);
      return Outcome.Verdict.of(runs.flatMap(each -> holds
          .filter(held -> !held.sameAs(each))
          .map(held -> Reason.Declaration.of(InItsDocument.class, type.display(),
              "%s runs on %s, but %s holds %s.", each.display(), document.get().display(), held.display())
              .withFix(new Fix.Help(String.format("Make it a Command<%s>.", held.display()))))));
    }
  }

  /**
   * A command is registered, by the identifier users call it by.
   */
  @Require(InItsDocument.class)
  record IsRegistered() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type.Record record && record.is(Command.class) && !record.has(Registered.class)
          ? Outcome.refused(Reason.Declaration.of(IsRegistered.class, record.display(),
              "%s is a command, so it is registered by the identifier users call it by.")
              .withFix(new Fix.Add("@Registered", "with that identifier, such as acme:kick")))
          : Outcome.holds();
    }
  }

  /**
   * Each component of a command is a word: a string, a number, a boolean or
   * an enum; an {@code Optional} of one, which users may leave out; or, last,
   * a {@code List} of them, taking the rest.
   */
  @Require(InItsDocument.class)
  record ComponentsAreWords() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type.Record record) || !record.is(Command.class)) {
        return Outcome.holds();
      }
      List<Component> components = record.components();
      for (int index = 0; index < components.size(); index++) {
        Use argument = components.get(index).type();
        Optional<Use> word = argument instanceof Use.Declared declared && (declared.is(Optional.class)
            || declared.is(List.class) && index == components.size() - 1)
                ? declared.arguments().stream().findFirst()
                : Optional.of(argument);
        if (word.filter(each -> Parameter.Declared.worded(each, true, true)
            && !(each instanceof Use.Declared declared && declared.type() instanceof Type.Record))
            .isEmpty()) {
          return Outcome.refused(Reason.Declaration.unkeepable(ComponentsAreWords.class,
              components.get(index).display(), argument.named()));
        }
      }
      return Outcome.holds();
    }
  }
}
