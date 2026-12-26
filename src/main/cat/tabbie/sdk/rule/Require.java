package cat.tabbie.sdk.rule;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * Names what something needs, all of which comes before it.
 *
 * <p>
 * On a record's component, it names the one type giving what the component
 * takes. What that is, is for the kind of type it is written on to say, by
 * rules of its own: a {@link Rule rule} takes a {@link Relation} of every
 * fact the rule named gave, and narrows it itself. A component asking for an
 * {@link Event} names nothing, since nothing gives it.
 *
 * <p>
 * On a type, it names what the type comes after, of its own kind, as
 * {@link Requirable} says, and hands nothing over. A rule runs only where each
 * one named ran and didn't refuse, so one mistake is refused once, by what it
 * breaks first, and also where an element inherits a fact from one of them;
 * so a rule with nothing to judge without another's fact names that one on
 * itself too. A moment happens after each one named, which happens when it
 * does.
 *
 * <p>
 * It means the same wherever it is written, and nothing needs itself through
 * it, by the rules beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.RECORD_COMPONENT})
@Ruled({Require.SameKind.class, Require.NamesOneSource.class, Require.WithoutCycle.class})
public @interface Require {

  /**
   * Returns what is needed: on a component, the one giving what it takes.
   *
   * @return the types, each a rule, a moment or a document
   */
  Class<? extends Requirable>[] value();

  /**
   * What one component takes, and from which type.
   *
   * @param about the component
   * @param from  the type giving it
   * @param what  what it takes, as written, such as
   *              {@code Relation<Retained>}
   */
  record Taken(@NonNull Component about, @NonNull Type from, @NonNull Use what) {

    /**
     * Reads what a component takes.
     *
     * @param component the component
     * @return what it takes, from the first type it names, or empty when it
     *         names none
     */
    public static Optional<Taken> by(@NonNull Component component) {
      return Required.named(component).findFirst().map(from -> new Taken(component, from, component.type()));
    }

    /**
     * Refuses taking what isn't given, with no fix yet, since what may be
     * taken instead is for the kind of type it is written on to say.
     *
     * @param rule  the rule judging it, which the refusal names
     * @param given what the type named does give, as a message says it
     * @return the refusal
     */
    public Reason.Declaration mistaken(@NonNull Class<? extends Rule<?>> rule, @NonNull String given) {
      return Reason.Declaration.of(rule, about.display(), "%s takes %s from %s, which gives %s.", what.display(),
          from.display(), given);
    }
  }

  /**
   * Everything a type requires.
   *
   * @param about the type
   * @param first what it comes after, on itself, which says where it applies
   * @param taken what each of its components takes
   */
  record Required(@NonNull Type about, @NonNull List<Type> first, @NonNull List<Taken> taken) {

    /**
     * Reads what a type requires.
     *
     * @param type the type
     * @return what it requires, nothing when it carries no {@code @Require}
     */
    public static Required by(@NonNull Type type) {
      return new Required(type, named(type).toList(), type instanceof Type.Record record
          ? record.components().stream().flatMap(component -> Taken.by(component).stream()).toList()
          : List.of());
    }

    /**
     * Streams what {@code @Require} names where it is written.
     *
     * @param element the type or component
     * @return the types, none when it carries no {@code @Require}
     */
    static Stream<Type> named(@NonNull Element element) {
      return element.annotation(Require.class).stream().flatMap(require -> require.types("value").stream());
    }

    /**
     * Returns everything it comes after.
     *
     * @return the types, each once
     */
    public List<Type> all() {
      return Stream.concat(first.stream(), taken.stream().map(Taken::from)).distinct().toList();
    }
  }

  /**
   * On a type, it names types of the type's own kind, as
   * {@link Requirable#kinds(Type)} says: a rule names rules, and a moment
   * moments.
   */
  record SameKind() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.has(Require.class)) {
        return Optional.empty();
      }
      List<Class<? extends Requirable>> kinds = Requirable.kinds(type);
      if (kinds.isEmpty()) {
        return Optional.of(Reason.Declaration.of(SameKind.class, type.display(),
            "%s carries @Require, but isn't a %s, so nothing comes after what it names.",
            Requirable.shown(Requirable.KINDS))
            .withFix(new Fix.Help("Remove @Require, or name what it takes on its components.")));
      }
      return Required.named(type)
          .filter(named -> Requirable.kinds(named).stream().noneMatch(kinds::contains))
          .findFirst()
          .map(named -> Reason.Declaration.of(SameKind.class, type.display(),
              "%s is a %s, but requires %s, which isn't.", Requirable.shown(kinds), named.display())
              .withFix(new Fix.Help(String.format("Require only a %s.", Requirable.shown(kinds)))));
    }
  }

  /**
   * A component takes what one type gives, so it names one.
   */
  record NamesOneSource() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Component && Required.named(element).count() > 1
          ? Optional.of(Reason.Declaration.of(NamesOneSource.class, element.display(),
              "%s takes what one type gives, but names several.")
              .withFix(new Fix.Help("Name the one giving it.")))
          : Optional.empty();
    }
  }

  /**
   * What a type requires never leads back to it, so there is an order to take
   * them in.
   */
  record WithoutCycle() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type
          ? cycle(type, type, List.of(type.display()), new HashSet<>())
              .map(path -> Reason.Declaration.of(WithoutCycle.class, type.display(),
                  "%s requires itself through @Require: %s.", path)
                  .withFix(new Fix.Help("Remove one of the requirements.")))
          : Optional.empty();
    }

    /**
     * Follows what a type requires until it leads back to it.
     *
     * @param type the type
     * @param from the type reached so far
     * @param path the types on the way, as they are shown
     * @param seen the types followed, so none is twice
     * @return the types on the way back, or empty when none leads back
     */
    private static Optional<String> cycle(Type type, Type from, List<String> path, Set<Type> seen) {
      for (Type required : Required.by(from).all()) {
        List<String> through = Stream.concat(path.stream(), Stream.of(required.display())).toList();
        if (required.equals(type)) {
          return Optional.of(String.join(", ", through));
        }
        if (seen.add(required)) {
          Optional<String> found = cycle(type, required, through, seen);
          if (found.isPresent()) {
            return found;
          }
        }
      }
      return Optional.empty();
    }
  }
}
