package cat.tabbie.sdk.dialogue;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import cat.tabbie.sdk.failure.Refusal;
import lombok.NonNull;

/**
 * What a moment says, and what it hears back: a question for the user, a
 * line typed into the running game, or a wait for the game's output. A
 * dialogue sends itself, as in {@code Dialogue.input("save-off").send()}, to
 * the {@link Delegate} showing dialogue for the work running now. A question
 * is asked once, while a plan is worked out; input and waits reach the
 * running game, and are refused when none runs.
 *
 * @param <Reply> what it hears back
 */
public sealed interface Dialogue<Reply> permits Dialogue.Question, Dialogue.Input, Dialogue.Await {

  /**
   * Sends it to the delegate showing dialogue for the work running now.
   *
   * @return what it hears back
   * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when
   *                 nothing shows dialogue here, nobody can answer, or no game
   *                 runs to hear it
   */
  default Reply send() throws Refusal {
    return Delegate.current().deliver(this);
  }

  /**
   * Asks the user for consent, such as to a game's licence.
   *
   * @param prompt the question
   * @return the question, answered {@link Consent#YES} or {@link Consent#NO}
   */
  static Question<Consent> consent(@NonNull String prompt) {
    return new Question<>(prompt, List.of(Consent.YES, Consent.NO));
  }

  /**
   * Types a line into the running game.
   *
   * @param line the line, without its ending
   * @return the input
   */
  static Input input(@NonNull String line) {
    return new Input(line);
  }

  /**
   * Waits for a line of the running game's output, after the moment's last
   * input.
   *
   * @param pattern a regular expression a line contains a match of
   * @param timeout how long to wait
   * @return the wait, heard back as the line that matched
   */
  static Await await(@NonNull String pattern, @NonNull Duration timeout) {
    return new Await(pattern, timeout);
  }

  /**
   * An answer to a question of consent.
   */
  enum Consent {

    /**
     * Consent given.
     */
    YES,

    /**
     * Consent refused.
     */
    NO
  }

  /**
   * A question for the user, asked once while a plan is worked out, else
   * answered by {@code --consent}, which picks the first choice, or by an
   * answer kept from before; with neither, it is refused.
   *
   * @param prompt  the question
   * @param choices the answers it takes, the one {@code --consent} picks first
   * @param <Answer> what it is answered with
   */
  record Question<Answer>(@NonNull String prompt, @NonNull List<Answer> choices) implements Dialogue<Answer> {

    /**
     * Copies the choices, and checks there is a prompt and a choice to make.
     *
     * @throws IllegalArgumentException when the prompt is blank or there are
     *                                  fewer than two choices
     */
    public Question {
      choices = List.copyOf(choices);
      if (prompt.isBlank() || choices.size() < 2) {
        throw new IllegalArgumentException("A question needs a prompt and at least two choices.");
      }
    }
  }

  /**
   * A line typed into the running game. It hears nothing back.
   *
   * @param line the line, without its ending
   */
  record Input(@NonNull String line) implements Dialogue<Void> {
  }

  /**
   * A wait for a line of the running game's output to match a pattern, such
   * as the game saying it saved, starting after the moment's last input. A
   * wait that runs out is refused.
   *
   * @param pattern a regular expression a line contains a match of
   * @param timeout how long to wait
   */
  record Await(@NonNull String pattern, @NonNull Duration timeout) implements Dialogue<String> {

    /**
     * Checks the pattern is a regular expression and the timeout positive.
     *
     * @throws IllegalArgumentException when the pattern does not compile, or
     *                                  the timeout is not positive
     */
    public Await {
      try {
        Pattern.compile(pattern);
      } catch (PatternSyntaxException exception) {
        throw new IllegalArgumentException("A wait's pattern is a regular expression.", exception);
      }
      if (timeout.isNegative() || timeout.isZero()) {
        throw new IllegalArgumentException("A wait's timeout is positive.");
      }
    }
  }

  /**
   * Whoever shows dialogue: a terminal, the GUI, the agent's log, a check.
   * Core supplies one for each front end, and binds it for the work it runs.
   */
  interface Delegate {

    /**
     * The delegate bound for the work running now, which {@link #call} binds
     * and {@link #current()} reads.
     */
    ScopedValue<Delegate> CURRENT = ScopedValue.newInstance();

    /**
     * Refuses every dialogue, since nothing shows it here: the delegate
     * {@link #current()} gives when none is bound.
     */
    Delegate REFUSING = new Delegate() {

      @Override
      public <Reply> Reply deliver(Dialogue<Reply> dialogue) throws Refusal {
        throw Refusal.of(switch (dialogue) {
          case Dialogue.Question<?> question -> String.format(
              "Nothing shows dialogue here, so nobody can answer \"%s\".", question.prompt());
          case Dialogue.Input input -> String.format(
              "Nothing shows dialogue here, so \"%s\" can't be typed into the game.", input.line());
          case Dialogue.Await await -> String.format(
              "Nothing shows dialogue here, so the game's output can't be waited on for \"%s\".", await.pattern());
        });
      }
    };

    /**
     * Shows one dialogue, and returns what it hears back.
     *
     * @param <Reply>  what the dialogue hears back
     * @param dialogue the dialogue
     * @return what it hears back
     * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when
     *                 nobody can answer, or no game runs to hear it
     */
    <Reply> Reply deliver(@NonNull Dialogue<Reply> dialogue) throws Refusal;

    /**
     * Returns the delegate bound for the work running now.
     *
     * @return the delegate, or one refusing every dialogue when none is bound
     */
    static Delegate current() {
      return CURRENT.orElse(REFUSING);
    }

    /**
     * Runs work with a delegate showing its dialogue, as the runner does for
     * each Cat's work and the checks do for theirs.
     *
     * @param <Result> what the work returns
     * @param delegate the delegate
     * @param work     the work
     * @return what the work returns
     * @throws IOException when the work fails or is refused
     */
    static <Result> Result call(@NonNull Delegate delegate, @NonNull Work<Result> work) throws IOException {
      return ScopedValue.where(CURRENT, delegate).call(work::call);
    }

    /**
     * Work run with a delegate bound.
     *
     * @param <Result> what it returns
     */
    @FunctionalInterface
    interface Work<Result> {

      /**
       * Does the work.
       *
       * @return what it returns
       * @throws IOException when it fails or is refused
       */
      Result call() throws IOException;
    }
  }
}
