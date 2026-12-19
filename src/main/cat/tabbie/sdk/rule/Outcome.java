package cat.tabbie.sdk.rule;

import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import lombok.NonNull;

/**
 * What one rule declares where it was built: that it holds and declares
 * nothing, a part other rules may read, or a refusal saying what is wrong
 * and how to put it right.
 *
 * @param <Part> what the rule declares
 */
public sealed interface Outcome<Part> permits Outcome.Holds, Outcome.Declares, Outcome.Refuses {

  /**
   * Holds, declaring nothing.
   *
   * @param <Part> what the rule declares
   * @return the outcome
   */
  static <Part> Outcome<Part> holds() {
    return new Holds<>();
  }

  /**
   * Declares a part.
   *
   * @param <Part> what the rule declares
   * @param part   the part
   * @return the outcome
   */
  static <Part> Outcome<Part> of(@NonNull Part part) {
    return new Declares<>(part);
  }

  /**
   * Refuses, saying why.
   *
   * @param <Part> what the rule declares
   * @param reason why
   * @return the outcome
   */
  static <Part> Outcome<Part> refused(@NonNull Reason reason) {
    return new Refuses<>(reason);
  }

  /**
   * Returns the part it declares.
   *
   * @return the part, or empty when it holds or refuses
   */
  default Optional<Part> declared() {
    return this instanceof Declares<Part>(Part part) ? Optional.of(part) : Optional.empty();
  }

  /**
   * It holds, and declares nothing here.
   *
   * @param <Part> what the rule declares
   */
  record Holds<Part>() implements Outcome<Part> {
  }

  /**
   * It declares a part.
   *
   * @param <Part> what the rule declares
   * @param part   the part
   */
  record Declares<Part>(@NonNull Part part) implements Outcome<Part> {
  }

  /**
   * It refuses.
   *
   * @param <Part> what the rule declares
   * @param reason why, with how to put it right
   */
  record Refuses<Part>(@NonNull Reason reason) implements Outcome<Part> {
  }
}
