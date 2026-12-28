package cat.tabbie.sdk.moment;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * A parameter's value before and after users change it: a document's, a
 * method's or a bundle's field's. Core hands the change first, as the value
 * {@link Given given} to the parameter, to the rules judging it, such as a
 * bound, then to each {@link Moment moment} at the change, such as one typing
 * a new difficulty into the running game. It may leave the value as it was:
 * then {@link #before()} and {@link #after()} are equal, and
 * {@link #changed()} is false. A change no moment takes applies at the next
 * start, and Tabbie says so.
 *
 * <p>
 * A moment's {@code before} may refuse the change, worked out as core plans
 * it; its {@code after} runs only while the game is up. Nothing is at a
 * change, as {@link NothingAt} says.
 *
 * @param <Value> the parameter's value
 * @param about   the document, method or field changing
 * @param before  the old value
 * @param after   the new value
 */
@Ruled({Moment.Planned.class, Moment.Refusable.class, Moment.WhileUp.class, Change.NothingAt.class,
    Change.OfItself.class})
public record Change<Value>(@NonNull Element about, @NonNull Value before, @NonNull Value after)
    implements Call, Given<Value> {

  /**
   * Returns the new value, the one about to be given.
   *
   * @return the value after
   */
  @Override
  public Value value() {
    return after;
  }

  /**
   * Picks a part of the value, so a method reacts to the parts it applies,
   * as in {@code change.map(Rcon::port).ifChanged(...)}.
   *
   * @param <Part> the part's type
   * @param part   reads the part from a value
   * @return the part before and after, about the same parameter
   */
  public <Part> Change<Part> map(@NonNull Function<? super Value, ? extends Part> part) {
    return new Change<>(about, part.apply(before), part.apply(after));
  }

  /**
   * Whether the value differs after the change.
   *
   * @return true when before and after differ
   */
  public boolean changed() {
    return !Objects.equals(before, after);
  }

  /**
   * Acts on the new value when it differs from the old one.
   *
   * @param action what to do with the new value
   * @throws IOException when the action fails or is refused
   */
  public void ifChanged(@NonNull Action<? super Value> action) throws IOException {
    if (changed()) {
      action.apply(after);
    }
  }

  /**
   * What a change method does with a new value, which may send dialogue.
   *
   * @param <Value> the value's type
   */
  @FunctionalInterface
  public interface Action<Value> {

    /**
     * Acts on a new value.
     *
     * @param after the new value
     * @throws IOException when the action fails or is refused
     */
    void apply(@NonNull Value after) throws IOException;
  }

  /**
   * A moment at a change takes the change of what it extends: a document's,
   * as the value it holds, such as {@code Moment<Change<Level>>} on a
   * document of a {@code Level}; or a shape's or a distribution's, whose
   * parameters change together as the type itself, such as
   * {@code Moment<Change<ServerProperties>>} on that shape.
   *
   * @param moments the call each moment takes
   */
  public record OfItself(@Require(Moment.Takes.class) @NonNull Relation<Moment.Taking> moments)
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Moment.Taking> taking = moments.about(element).filter(each -> each.takes(Change.class));
      if (taking.isEmpty()) {
        return Outcome.holds();
      }
      Type type = taking.get().about();
      Optional<Use> changed = taking.get().call().arguments().stream().findFirst();
      Optional<Use> value = type.argument(Document.class);
      if (value.isPresent()) {
        return changed.filter(each -> each.sameAs(value.get())).isPresent()
            ? Outcome.holds()
            : Outcome.refused(Reason.Declaration.of(OfItself.class, type.display(),
                "%s is a document of %s, but is at a change of %s.", value.get().display(),
                changed.map(Use::display).orElse("nothing"))
                .withFix(new Fix.Help(String.format("Extend Moment<Change<%s>>.", value.get().display()))));
      }
      return changed.filter(Use.Declared.class::isInstance)
          .map(Use.Declared.class::cast)
          .map(Use.Declared::type)
          .filter(each -> type.is(each) && (each.is(Shaped.Place.class) || each.is(Distribution.class)))
          .isPresent()
              ? Outcome.holds()
              : Outcome.refused(Reason.Declaration.of(OfItself.class, type.display(),
                  "%s is at a change of %s, but isn't that document, shape or distribution.",
                  changed.map(Use::display).orElse("nothing"))
                  .withFix(new Fix.Help("Extend what changes, and take its change.")));
    }
  }

  /**
   * Nothing is at a change: core puts the new value, so there is nothing an
   * {@link At} could return in its place. A moment acts before and after it.
   *
   * @param ats the call each {@code At} takes
   */
  public record NothingAt(@Require(At.Takes.class) @NonNull Relation<Moment.Taking> ats) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(ats.about(element)
          .map(taking -> Reason.Declaration.of(NothingAt.class, taking.about().display(),
              "%s is at a change, but core puts the new value, so nothing is at a change.")
              .withFix(new Fix.Help("Make it a Moment, acting before or after the change."))));
    }
  }
}
