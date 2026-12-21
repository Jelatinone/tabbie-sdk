package cat.tabbie.sdk.rule;

import java.util.List;

import cat.tabbie.sdk.failure.Reason;
import lombok.NonNull;

/**
 * What follows from an element a rule processed: nothing, a fact other rules
 * may take, something happening, or a refusal saying what is wrong and how to
 * put it right. A rule gives one fact at an element at most, so a
 * {@link Relation} holds one at each.
 *
 * @param <Follows> the kind of fact the rule gives
 */
public sealed interface Outcome<Follows extends Fact>
    permits Outcome.Holds, Outcome.Gives, Outcome.Happens, Outcome.Refuses {

  /**
   * Holds, giving nothing.
   *
   * @param <Follows> the kind of fact the rule gives
   * @return the outcome
   */
  static <Follows extends Fact> Outcome<Follows> holds() {
    return new Holds<>();
  }

  /**
   * Gives a fact.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param fact      the fact
   * @return the outcome
   */
  static <Follows extends Fact> Outcome<Follows> of(@NonNull Follows fact) {
    return new Gives<>(fact);
  }

  /**
   * Makes things happen as the code is read, each judged where it happens.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param moments   what happens, in the order it is judged
   * @return the outcome
   */
  static <Follows extends Fact> Outcome<Follows> happens(@NonNull List<? extends Moment> moments) {
    return new Happens<>(List.copyOf(moments));
  }

  /**
   * Refuses, saying why.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param reason    why
   * @return the outcome
   */
  static <Follows extends Fact> Outcome<Follows> refused(@NonNull Reason reason) {
    return new Refuses<>(reason);
  }

  /**
   * Nothing is wrong, and nothing follows.
   *
   * @param <Follows> the kind of fact the rule gives
   */
  record Holds<Follows extends Fact>() implements Outcome<Follows> {
  }

  /**
   * A fact follows.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param fact      the fact
   */
  record Gives<Follows extends Fact>(@NonNull Follows fact) implements Outcome<Follows> {
  }

  /**
   * Things happen as the code is read, such as a parameter's default, which
   * is a change into that value, and one into each of its fields. Each is
   * judged at the element it is about, by the rules asking for it, and a
   * refusal is of the element the rule processed. Nothing of them is kept, so
   * no rule takes them.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param moments   what happens, in the order it is judged
   */
  record Happens<Follows extends Fact>(@NonNull List<Moment> moments) implements Outcome<Follows> {

    /**
     * Copies what happens.
     */
    public Happens {
      moments = List.copyOf(moments);
    }
  }

  /**
   * Something is wrong.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param reason    why, with how to put it right
   */
  record Refuses<Follows extends Fact>(@NonNull Reason reason) implements Outcome<Follows> {
  }
}
