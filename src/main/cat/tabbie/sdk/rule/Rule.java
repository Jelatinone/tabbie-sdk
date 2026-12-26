package cat.tabbie.sdk.rule;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * One step of reasoning about code, declared by the annotation or type that
 * names it with {@link Ruled}. It processes each element it runs at, and what
 * follows is an {@link Outcome}: a {@link Fact} other rules may take, a
 * refusal saying what is wrong and how to put it right, or nothing.
 *
 * <p>
 * A rule runs at each element the annotation naming it is written on, or
 * carried on, by an annotation written there that carries it; a rule a type
 * names runs at that type and at every type extending it. The annotation's
 * {@code @Target} says which kinds of element those can be, so a rule
 * narrows the element it is handed to the kinds it judges, and passes any
 * other.
 *
 * <p>
 * What the code says itself, a rule reads from its element. What another rule
 * worked out, it takes as a component, naming that rule with
 * {@link Require @Require}: a {@link Relation} of every fact it gave, which
 * the rule narrows itself, such as to the one
 * {@link Relation#about(Element) about} its element. A rule taking nothing has
 * no components. A rule with nothing to judge without another's fact names
 * that rule on itself too, so it runs only where that one ran and didn't
 * refuse.
 *
 * <p>
 * A runtime rule may ask for an {@link Event} too, such as a parameter about to
 * change. It then runs not as the code is read, but each time that happens, and
 * refuses it or lets it.
 *
 * <p>
 * A rule is one of two kinds. A {@link Compile compile rule} concludes only
 * from what is there, so it runs while a module compiles, where a refusal is
 * a javac error, and again as the registry loads the module, so a module
 * compiled against another SDK meets the same rules. A {@link Runtime runtime
 * rule} concludes from what isn't there, such as a distribution no module
 * registers, or needs the loaded code, so it runs only once every module is
 * loaded. A runtime rule may require a compile rule; a compile rule never
 * requires a runtime rule.
 *
 * <p>
 * Where a rule isn't named, an element may take the fact it gave at others, as
 * {@link #inheritsFrom(Element)} names them, such as what a method
 * overrides; a rule requiring that fact then runs there too.
 *
 * @param <Follows> the kind of fact it gives, {@link Refused} for a check
 */
@Ruled({Rule.IsRecord.class, Rule.OneKind.class, Rule.InheritingTakesNothing.class,
    Rule.EventOnlyJudged.class, Rule.CompileFirst.class, Rule.TakesWhatIsGiven.class,
    Require.WithoutCycle.class})
public sealed interface Rule<Follows extends Fact> extends Requirable permits Rule.Compile, Rule.Runtime {

  /**
   * Processes an element this rule runs at.
   *
   * @param element the element
   * @return a fact, a refusal saying what is wrong and how to put it right, or
   *         nothing
   */
  @NonNull
  Outcome<Follows> process(@NonNull Element element);

  /**
   * Names, for an element this rule isn't named at, the elements whose fact
   * it takes: that of the first with one. A rule saying so takes nothing
   * itself, since one of those elements may be in another module, where no
   * other rule's facts are at hand while this one compiles.
   *
   * @param element the element
   * @return the elements, in the order it takes the first, empty when it
   *         takes none, as by default
   */
  @NonNull
  default List<Element> inheritsFrom(@NonNull Element element) {
    return List.of();
  }

  /**
   * A rule concluding only from what is there, run while a module compiles and
   * again as the registry loads it.
   *
   * @param <Follows> the kind of fact it gives
   */
  non-sealed interface Compile<Follows extends Fact> extends Rule<Follows> {

    /**
     * A compile rule that only judges: what follows is a refusal, or nothing.
     */
    interface Check extends Compile<Refused> {

      /**
       * Judges an element this rule runs at.
       *
       * @param element the element
       * @return the refusal, or empty when the element passes
       */
      @NonNull
      Optional<Reason.Declaration> refusal(@NonNull Element element);

      /**
       * {@inheritDoc}
       *
       * @apiNote derived from {@link #refusal(Element)}
       */
      @Override
      default Outcome<Refused> process(@NonNull Element element) {
        return refusal(element).<Outcome<Refused>>map(Outcome::refused).orElseGet(Outcome::holds);
      }
    }
  }

  /**
   * A rule concluding from what isn't there, or needing the loaded code, run
   * only once every module is loaded.
   *
   * @param <Follows> the kind of fact it gives
   */
  non-sealed interface Runtime<Follows extends Fact> extends Rule<Follows> {

    /**
     * A runtime rule that only judges: what follows is a refusal, or nothing.
     */
    interface Check extends Runtime<Refused> {

      /**
       * Judges an element this rule runs at.
       *
       * @param element the element
       * @return the refusal, or empty when the element passes
       */
      @NonNull
      Optional<? extends Reason> refusal(@NonNull Element element);

      /**
       * {@inheritDoc}
       *
       * @apiNote derived from {@link #refusal(Element)}
       */
      @Override
      default Outcome<Refused> process(@NonNull Element element) {
        return refusal(element).<Outcome<Refused>>map(Outcome::refused).orElseGet(Outcome::holds);
      }
    }
  }

  /**
   * A rule is a public record, so an ordinance can build it from the facts it
   * takes.
   */
  record IsRecord() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type.Class || element instanceof Type.Enum
          || element instanceof Type.Record record && !record.modifiers().contains(Modifier.PUBLIC)
              ? Optional.of(Reason.Declaration.of(IsRecord.class, element.display(),
                  "%s is a rule, but isn't a public record.")
                  .withFix(new Fix.Help("Make it a public record of the facts it takes.")))
              : Optional.empty();
    }
  }

  /**
   * A rule is a compile rule or a runtime rule, never both.
   */
  record OneKind() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type.Record type && type.is(Compile.class) && type.is(Runtime.class)
          ? Optional.of(Reason.Declaration.of(OneKind.class, type.display(),
              "%s is a compile rule and a runtime rule.")
              .withFix(new Fix.Help("Keep the kind it is: compile, from what is there, or runtime.")))
          : Optional.empty();
    }
  }

  /**
   * A rule saying where it inherits from takes nothing: it may be processed
   * at another module's element, where no other rule's facts are at hand.
   */
  record InheritingTakesNothing() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type)
          || type.methods().stream().noneMatch(method -> method.name().equals("inheritsFrom"))) {
        return Optional.empty();
      }
      return type.components().stream()
          .findFirst()
          .map(component -> Reason.Declaration.of(InheritingTakesNothing.class, component.display(),
              "%s is taken by a rule that inherits, which may run where no rule gives it.")
              .withFix(new Fix.Help("Read what it needs from the element.")));
    }
  }

  /**
   * A rule asking for an {@link Event} is a runtime check asking for that one:
   * it runs each time the event happens, so nothing could take a fact it gave.
   */
  record EventOnlyJudged() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type)) {
        return Optional.empty();
      }
      long asked = type.components().stream()
          .filter(component -> component.type() instanceof Use.Declared event && event.type().is(Event.class))
          .count();
      return asked == 0 || asked == 1 && type.is(Runtime.Check.class)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(EventOnlyJudged.class, type.display(),
              "%s asks for an event, so it only judges that one, each time it happens.")
              .withFix(new Fix.Help("Make it a Rule.Runtime.Check asking for one event.")));
    }
  }

  /**
   * A compile rule requires only compile rules, since it runs where no runtime
   * rule does.
   */
  record CompileFirst() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && type.is(Compile.class)
          ? Require.Required.by(type).all().stream()
              .filter(required -> required.is(Runtime.class))
              .findFirst()
              .map(required -> Reason.Declaration.of(CompileFirst.class, type.display(),
                  "%s is a compile rule, but requires %s, a runtime rule.", required.display())
                  .withFix(new Fix.Help("Make it a runtime rule, or require only compile rules.")))
          : Optional.empty();
    }
  }

  /**
   * Each component of a rule, but an {@link Event}, names the rule giving what
   * it takes, and takes a {@link Relation} of the fact that rule gives.
   */
  record TakesWhatIsGiven() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type.Record type
          ? type.components().stream()
              .filter(component -> !(component.type() instanceof Use.Declared asked && asked.type().is(Event.class)))
              .flatMap(component -> judged(component).stream())
              .findFirst()
          : Optional.empty();
    }

    /**
     * Judges one component.
     *
     * @param component the component
     * @return the refusal, or empty when it takes what its rule gives
     */
    private static Optional<Reason.Declaration> judged(Component component) {
      Optional<Require.Taken> taken = Require.Taken.by(component);
      if (taken.isEmpty()) {
        return Optional.of(Reason.Declaration.of(TakesWhatIsGiven.class, component.display(),
            "%s doesn't say which rule gives it.")
            .withFix(new Fix.Help("""
                Name the one rule giving it, with @Require; what the code says itself is read from the element.""")));
      }
      Use what = taken.get().what();
      if (!(what instanceof Use.Declared relation) || !relation.is(Relation.class)) {
        return Optional.of(Reason.Declaration.of(TakesWhatIsGiven.class, component.display(),
            "%s takes %s, but a rule takes every fact another gives, as a Relation.", what.display())
            .withFix(new Fix.Help("Take a Relation of what it gives, and narrow it, such as with about(element).")));
      }
      Type source = taken.get().from();
      Optional<Type> given = source.argument(Compile.class)
          .or(() -> source.argument(Runtime.class))
          .filter(Use.Declared.class::isInstance)
          .map(Use.Declared.class::cast)
          .map(Use.Declared::type)
          .filter(fact -> !fact.isExactly(Refused.class) && !fact.is(Event.class));
      return given.isPresent() && given.equals(relation.arguments().stream()
          .findFirst()
          .filter(Use.Declared.class::isInstance)
          .map(Use.Declared.class::cast)
          .map(Use.Declared::type))
          ? Optional.empty()
          : Optional.of(taken.get().mistaken(TakesWhatIsGiven.class, given.map(Type::display).orElse("no fact"))
              .withFix(new Fix.Help("Take a Relation of what it gives.")));
    }
  }
}
