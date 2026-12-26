package cat.tabbie.sdk.metatabbie;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

import cat.tabbie.sdk.dialogue.Dialogue;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.moment.Start;
import lombok.NonNull;

/**
 * Something users agree to before a Cat starts, such as a game's license: a
 * document holding when it was agreed to, asked for before a start until it
 * is, and a moment refusing the start until then. A type extending it says
 * what is asked with {@link #question()}, and where the answer is kept, such
 * as {@link Home @Home}, so it is asked once for every Cat:
 *
 * <pre>{@code
 * @Home
 * interface LicenseAccepted extends Agreement {
 *
 *   @Override
 *   default String question() {
 *     return "Do you accept the license?";
 *   }
 * }
 * }</pre>
 *
 * <p>
 * A moment needing the answer, such as one writing a license file, names it
 * with {@link cat.tabbie.sdk.rule.Require @Require}, and so comes after it.
 * No registered type is around it, so it is only for extending, and isn't
 * kept itself.
 */
public interface Agreement extends Document<Optional<Instant>>, Moment<Start> {

  /**
   * Returns what users are asked to agree to.
   *
   * @return the question, such as {@code Do you accept the license?}
   */
  @NonNull
  String question();

  /**
   * Returns when it was agreed to, nothing until it is.
   *
   * @return the time, or empty until it is agreed to
   */
  @Override
  default Optional<Instant> get() {
    return Optional.empty();
  }

  /**
   * Asks users to agree, unless they have, and refuses the start until they
   * do.
   *
   * @param start the start
   * @throws IOException when the question can't be asked, or a
   *                     {@link Refusal} when it isn't agreed to
   */
  @Override
  default void before(@NonNull Start start) throws IOException {
    if (get().isEmpty() && Dialogue.consent(question()).send() == Dialogue.Consent.YES) {
      put(Optional.of(Instant.now()));
    }
    if (get().isEmpty()) {
      throw Refusal.of("The Cat starts only once this is agreed to: %s", question());
    }
  }
}
