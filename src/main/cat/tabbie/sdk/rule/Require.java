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
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.moment.At;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Names what something needs, all of which comes before it.
 *
 * <p>
 * On a record's component, it names the one type giving what the component
 * takes: a {@link Rule rule}'s component takes a {@link Relation} of every
 * fact the rule named gave, and narrows it itself. A rule's component asking
 * for an {@link Event} names nothing, since nothing gives it.
 *
 * <p>
 * On a method without a body of a {@link cat.tabbie.sdk.moment.Moment moment}
 * or an {@link cat.tabbie.sdk.moment.At At}, a need, it names the one type
 * giving what the method returns, which Tabbie hands over: a document's value
 * or its {@link cat.tabbie.sdk.moment.Change Change}, a shape itself, or a
 * rule's facts. The moment acts after that source's own moments at the same
 * call.
 *
 * <p>
 * On a type, it names what the type comes after, of its own kind among those
 * {@link Requirable#ORDERED ordered}, and hands nothing over. A rule runs only
 * where each one named ran and didn't refuse, so one mistake is refused once,
 * by what it breaks first, and also where an element inherits a fact from one
 * of them; so a rule with nothing to judge without another's fact names that
 * one on itself too. A moment or an {@code At} acts after each one named, at
 * the same call.
 *
 * <p>
 * It means the same wherever it is written, and nothing needs itself through
 * it, by the rules beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Ruled({Require.SameKind.class, Require.NamesOneSource.class, Require.OnNeed.class, Require.HandedOver.class,
    Require.WithoutCycle.class})
public @interface Require {

  /**
   * Returns what is needed: on a component or a method, the one giving what
   * it takes.
   *
   * @return the types, each one of {@link Requirable}'s kinds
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
   * @param about  the type
   * @param first  what it comes after, on itself, which says where it applies
   * @param taken  what each of its components takes
   * @param needed what each of its needs names, the methods it declares
   */
  record Required(@NonNull Type about, @NonNull List<Type> first, @NonNull List<Taken> taken,
      @NonNull List<Type> needed) {

    /**
     * Copies the lists.
     */
    public Required {
      first = List.copyOf(first);
      taken = List.copyOf(taken);
      needed = List.copyOf(needed);
    }

    /**
     * Reads what a type requires.
     *
     * @param type the type
     * @return what it requires, nothing when it carries no {@code @Require}
     */
    public static Required by(@NonNull Type type) {
      return new Required(type, named(type).toList(), type instanceof Type.Record record
          ? record.components().stream().flatMap(component -> Taken.by(component).stream()).toList()
          : List.of(), type.methods().stream()
              .flatMap(Required::named)
              .distinct()
              .toList());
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
      return Stream.of(first.stream(), taken.stream().map(Taken::from), needed.stream())
          .flatMap(each -> each)
          .distinct()
          .toList();
    }
  }

  /**
   * On a type, it names types of the type's own kind among those
   * {@link Requirable#ORDERED ordered}: a rule names rules, and a moment
   * moments. A document or a shape comes after nothing, since it doesn't act
   * at a time.
   */
  record SameKind() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.has(Require.class)) {
        return Outcome.holds();
      }
      List<Class<? extends Requirable>> kinds = Requirable.kinds(type).stream()
          .filter(Requirable.ORDERED::contains)
          .toList();
      if (kinds.isEmpty()) {
        return Outcome.refused(Reason.Declaration.of(SameKind.class, type.display(),
            "%s carries @Require, but isn't a %s, so nothing comes after what it names.",
            Requirable.shown(Requirable.ORDERED))
            .withFix(new Fix.Help("Remove @Require, or name what it takes on its components or needs.")));
      }
      return Outcome.Verdict.of(Required.named(type)
          .filter(named -> Requirable.kinds(named).stream().noneMatch(kinds::contains))
          .findFirst()
          .map(named -> Reason.Declaration.of(SameKind.class, type.display(),
              "%s is a %s, but requires %s, which isn't.", Requirable.shown(kinds), named.display())
              .withFix(new Fix.Help(String.format("Require only a %s.", Requirable.shown(kinds))))));
    }
  }

  /**
   * A component or a need takes what one type gives, so it names one.
   */
  record NamesOneSource() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return (element instanceof Component || element instanceof Method)
          && Required.named(element).count() > 1
          ? Outcome.refused(Reason.Declaration.of(NamesOneSource.class, element.display(),
              "%s takes what one type gives, but names several.")
              .withFix(new Fix.Help("Name the one giving it.")))
          : Outcome.holds();
    }
  }

  /**
   * On a method, it names a need's source: the method has no body and takes
   * nothing, so Tabbie answers it, and it is a
   * {@link cat.tabbie.sdk.moment.Moment moment}'s or an
   * {@link cat.tabbie.sdk.moment.At At}'s, which Tabbie implements.
   */
  record OnNeed() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !method.has(Require.class)) {
        return Outcome.holds();
      }
      Type type = method.declaring();
      boolean acting = type.is(Moment.class) || type.is(At.class);
      return acting && method.modifiers().contains(Modifier.ABSTRACT) && method.arguments().isEmpty()
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.displaced(OnNeed.class, type.display(method), "Require",
              "a moment's or an At's method without a body, taking nothing"));
    }
  }

  /**
   * On a need, it names what Tabbie hands over, and the method returns what
   * that gives: a document's value or its
   * {@link cat.tabbie.sdk.moment.Change Change}, a shape itself, or a rule's
   * facts as a {@link Relation}. A document or a shape is the asking type's,
   * or of a type it extends, or a {@link Patch patch}'s, reached through the
   * one parameter of the asking type naming the patch, as a server's settings
   * read the World it runs.
   */
  @Require({OnNeed.class, NamesOneSource.class})
  record HandedOver() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method)) {
        return Outcome.holds();
      }
      Optional<Type> named = Required.named(method).findFirst();
      if (named.isEmpty()) {
        return Outcome.holds();
      }
      Type source = named.get();
      Optional<String> gives = gives(source, method.returns());
      if (gives.isPresent()) {
        return Outcome.refused(Reason.Declaration.of(HandedOver.class, method.declaring().display(method),
            "%s returns %s, but %s gives %s.", method.returns().display(), source.display(), gives.get())
            .withFix(new Fix.Help(String.format("Return %s.", gives.get()))));
      }
      return source.is(Rule.class) ? Outcome.holds() : Outcome.Verdict.of(reached(method, source));
    }

    /**
     * Says what a source gives, when a need returns something else.
     *
     * @param source  the source
     * @param returns what the need returns
     * @return what the source gives, as a message says it, or empty when the
     *         need returns it
     */
    private static Optional<String> gives(Type source, Use returns) {
      if (source.is(Rule.class)) {
        Optional<Use> fact = source.argument(Rule.class);
        return returns instanceof Use.Declared relation && relation.is(Relation.class) && fact.isPresent()
            && relation.arguments().stream().findFirst().filter(each -> each.sameAs(fact.get())).isPresent()
                ? Optional.empty()
                : Optional.of(String.format("a Relation<%s>", fact.map(Use::display).orElse("Fact")));
      }
      if (Document.declared(source)) {
        Optional<Use> value = source.argument(Document.class);
        boolean holds = value.filter(returns::sameAs).isPresent() || returns instanceof Use.Declared change
            && change.is(Change.class)
            && value.filter(each -> change.arguments().stream().findFirst().filter(each::sameAs).isPresent())
                .isPresent();
        return holds
            ? Optional.empty()
            : Optional.of(String.format("its value, %s, or its change", value.map(Use::display).orElse("nothing")));
      }
      if (source.is(Shaped.Place.class)) {
        return returns instanceof Use.Declared shape && shape.type().equals(source)
            ? Optional.empty()
            : Optional.of(String.format("the shape itself, %s", source.display()));
      }
      return Optional.of("nothing Tabbie hands over: a need names a document, a shape or a rule");
    }

    /**
     * Judges whether the asking type reaches a document or a shape.
     *
     * @param method the need
     * @param source the document or shape
     * @return the refusal, or empty when it reaches it
     */
    private static Optional<Reason.Declaration> reached(Method method, Type source) {
      Type asking = method.declaring();
      Type owner = source.outermost();
      if (asking.lineage().stream().anyMatch(each -> each.outermost().is(owner))) {
        return Optional.empty();
      }
      List<Parameter.Declared> naming = Stream.concat(Parameter.Declared.declaredOn(asking).stream(),
          Parameter.Declared.inheritedBy(asking).stream())
          .filter(parameter -> parameter.type() instanceof Use.Declared named && named.type().equals(owner))
          .toList();
      return owner.is(Patch.class) && naming.size() == 1
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(HandedOver.class, asking.display(method), naming.size() > 1
              ? "%1$s reads %2$s, of %3$s, but several of its parameters name one, so nothing says which."
              : """
                  %1$s reads %2$s, which belongs to %3$s. It sees its own type's shapes and documents, those of \
                  what it extends, and a patch's through the parameter naming it.""",
              source.display(), owner.display())
              .withFix(new Fix.Help(naming.size() > 1
                  ? "Read it where one parameter names the patch."
                  : String.format("Extend %s, or name it with a parameter.", owner.display()))));
    }
  }

  /**
   * What a type requires never leads back to it, so there is an order to take
   * them in.
   */
  record WithoutCycle() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type
          ? Outcome.Verdict.of(cycle(type, type, List.of(type.display()), new HashSet<>())
              .map(path -> Reason.Declaration.of(WithoutCycle.class, type.display(),
                  "%s requires itself through @Require: %s.", path)
                  .withFix(new Fix.Help("Remove one of the requirements."))))
          : Outcome.holds();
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
