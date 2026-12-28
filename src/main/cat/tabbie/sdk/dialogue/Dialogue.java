package cat.tabbie.sdk.dialogue;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import cat.tabbie.sdk.failure.Refusal;
import lombok.NonNull;

/**
 * What work says, and what it hears back: a question for the user, a line
 * typed into the running game, a wait for the game's output, or how far work
 * has come. A dialogue sends itself, as in
 * {@code Dialogue.input("save-off").send()}, to the {@link Delegate} showing
 * dialogue for the work running now. A question is asked once, while a plan
 * is worked out; input and waits reach the running game, and are refused when
 * none runs; progress is shown as work goes, and dropped where nothing shows
 * it.
 *
 * @param <Reply> what it hears back
 */
public sealed interface Dialogue<Reply> permits Dialogue.Question, Dialogue.Input, Dialogue.Await, Dialogue.Progress {

  /**
   * Sends it to the delegate showing dialogue for the work running now.
   *
   * @return what it hears back
   * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when
   *                 it needs an answer or a game, and nothing shows dialogue
   *                 here, nobody can answer, or no game runs to hear it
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
   * Says how far work on a subject has come, out of how much there is.
   *
   * @param subject   what the work is on, such as a file's address
   * @param completed how much is done
   * @param total     how much there is
   * @param unit      what is counted
   * @return the progress
   */
  static Progress progress(@NonNull String subject, long completed, long total, @NonNull Progress.Unit unit) {
    return new Progress(subject, completed, OptionalLong.of(total), unit);
  }

  /**
   * Says how far work on a subject has come, when how much there is isn't
   * known.
   *
   * @param subject   what the work is on, such as a file's address
   * @param completed how much is done
   * @param unit      what is counted
   * @return the progress
   */
  static Progress progress(@NonNull String subject, long completed, @NonNull Progress.Unit unit) {
    return new Progress(subject, completed, OptionalLong.empty(), unit);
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
   * How far work on a subject has come, counted in a unit, such as a
   * download's bytes. It hears nothing back: it is shown as work goes, and
   * dropped where nothing shows dialogue.
   *
   * @param subject   what the work is on, such as a file's address
   * @param completed how much is done
   * @param total     how much there is, or empty when it isn't known
   * @param unit      what is counted
   */
  record Progress(
      @NonNull String subject,
      long completed,
      @NonNull OptionalLong total,
      @NonNull Unit unit) implements Dialogue<Void> {

    /**
     * Checks the counts.
     *
     * @throws IllegalArgumentException when a count is negative
     */
    public Progress {
      if (completed < 0 || total.isPresent() && total.getAsLong() < 0) {
        throw new IllegalArgumentException("Progress counts are not negative.");
      }
    }

    /**
     * Renders it as one line for a person, with the share done when how much
     * there is is known and not yet reached.
     *
     * @return the rendered line
     */
    @NonNull
    public String render() {
      String done = unit.render(completed);
      if (total.isEmpty() || total.getAsLong() == completed) {
        return String.format("%s  %s", subject, done);
      }
      long whole = total.getAsLong();
      return String.format(Locale.ROOT, "%s  %s of %s (%d%%)", subject, done, unit.render(whole),
          whole == 0 ? 100 : completed * 100 / whole);
    }

    /**
     * What progress counts.
     */
    public enum Unit {

      /**
       * Bytes, rendered in binary multiples.
       */
      BYTE {
        @Override
        public String render(long count) {
          if (count < 1024) {
            return String.format(Locale.ROOT, "%d B", count);
          }
          int exponent = (63 - Long.numberOfLeadingZeros(count)) / 10;
          return String.format(Locale.ROOT, "%.1f %ciB", count / Math.pow(1024, exponent),
              "KMGTPE".charAt(exponent - 1));
        }
      },

      /**
       * Archive entries.
       */
      ENTRY {
        @Override
        public String render(long count) {
          return String.format(Locale.ROOT, count == 1 ? "%d entry" : "%d entries", count);
        }
      },

      /**
       * Files.
       */
      FILE {
        @Override
        public String render(long count) {
          return String.format(Locale.ROOT, count == 1 ? "%d file" : "%d files", count);
        }
      };

      /**
       * Renders a count of this unit.
       *
       * @param count how many
       * @return the rendered count
       */
      public abstract String render(long count);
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
     * Refuses every dialogue that needs an answer or a game, since nothing
     * shows dialogue here, and drops progress: the delegate {@link #current()}
     * gives when none is bound.
     */
    Delegate REFUSING = new Delegate() {

      @Override
      public <Reply> Reply deliver(Dialogue<Reply> dialogue) throws Refusal {
        switch (dialogue) {
          case Dialogue.Progress _ -> {
            return null;
          }
          case Dialogue.Question<?> question -> throw Refusal.of(String.format(
              "Nothing shows dialogue here, so nobody can answer \"%s\".", question.prompt()));
          case Dialogue.Input input -> throw Refusal.of(String.format(
              "Nothing shows dialogue here, so \"%s\" can't be typed into the game.", input.line()));
          case Dialogue.Await await -> throw Refusal.of(String.format(
              "Nothing shows dialogue here, so the game's output can't be waited on for \"%s\".", await.pattern()));
        }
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
