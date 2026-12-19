package cat.tabbie.sdk.rule;

import cat.tabbie.sdk.failure.Reason;
import lombok.NonNull;

/**
 * What follows from the facts one rule read: nothing, a fact other rules may
 * read, or a refusal saying what is wrong and how to put it right.
 *
 * @param <Follows> the kind of fact the rule gives
 */
public sealed interface Outcome<Follows extends Fact> permits Outcome.Holds, Outcome.Gives, Outcome.Refuses {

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
   * Something is wrong.
   *
   * @param <Follows> the kind of fact the rule gives
   * @param reason    why, with how to put it right
   */
  record Refuses<Follows extends Fact>(@NonNull Reason reason) implements Outcome<Follows> {
  }
}
