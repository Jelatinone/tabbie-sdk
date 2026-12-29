package cat.tabbie.sdk.testing;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import cat.tabbie.sdk.dialogue.Dialogue;
import cat.tabbie.sdk.failure.Refusal;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * A dialogue delegate for tests, standing for whoever shows dialogue. It
 * writes down every dialogue sent to it, in order, as the dialogue itself, so
 * a test compares them with what it expects. It answers each question with the
 * choice at one index of the question's choices, the first as
 * {@code --consent} picks it, and each wait hears the line it was given.
 * Input and progress hear nothing back.
 *
 * @apiNote What it is sent changes it, so a test makes its own. It is safe for
 *          concurrent use, as core's delegates are.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class MockDelegate implements Dialogue.Delegate {

  int choice;

  String heard;

  List<Dialogue<?>> said = new ArrayList<>();

  /**
   * Makes a delegate, with nothing said to it yet.
   *
   * @param choice which of a question's choices it answers with, 0 for the
   *               first
   * @param heard  the line each wait hears, as if the game wrote it
   * @throws IllegalArgumentException when the choice is negative
   */
  private MockDelegate(int choice, @NonNull String heard) {
    if (choice < 0) {
      throw new IllegalArgumentException("A delegate's choice is an index, from 0.");
    }
    this.choice = choice;
    this.heard = heard;
  }

  /**
   * Gives a delegate answering each question with its first choice, as
   * {@code --consent} does, and hearing an empty line for each wait.
   *
   * @return the delegate, with nothing said yet
   */
  public static MockDelegate consenting() {
    return answering(0, "");
  }

  /**
   * Gives a delegate answering each question with the choice at an index, and
   * hearing a line for each wait.
   *
   * @param choice which choice it answers with, 0 for the first
   * @param heard  the line each wait hears
   * @return the delegate, with nothing said yet
   * @throws IllegalArgumentException when the choice is negative
   */
  public static MockDelegate answering(int choice, @NonNull String heard) {
    return new MockDelegate(choice, heard);
  }

  /**
   * Returns every dialogue sent so far, in order.
   *
   * @return the dialogues, empty when none was
   */
  public synchronized List<Dialogue<?>> said() {
    return List.copyOf(said);
  }

  /**
   * Writes the dialogue down and answers it.
   *
   * @param <Reply>  what the dialogue replies with
   * @param dialogue the dialogue
   * @return the chosen choice for a question, the line heard for a wait, and
   *         nothing for input or progress
   * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when a
   *                 question has no choice at this delegate's index
   */
  @Override
  @SuppressWarnings("unchecked")
  public synchronized <Reply> Reply deliver(@NonNull Dialogue<Reply> dialogue) throws Refusal {
    said.add(dialogue);
    return switch (dialogue) {
      case Dialogue.Question<?> question -> {
        if (choice >= question.choices().size()) {
          throw Refusal.of("Nobody can answer \"%s\" with choice %d of %d.", question.prompt(), choice,
              question.choices().size());
        }
        yield (Reply) question.choices().get(choice);
      }
      case Dialogue.Await _ -> (Reply) heard;
      case Dialogue.Input _, Dialogue.Progress _ -> null;
    };
  }

  /**
   * Runs work with this delegate showing its dialogue, as core binds one for
   * the work it runs.
   *
   * @param <Result> what the work returns
   * @param work     the work
   * @return what it returns
   * @throws IOException when it fails or is refused
   */
  public <Result> Result run(@NonNull Dialogue.Delegate.Work<Result> work) throws IOException {
    return Dialogue.Delegate.call(this, work);
  }
}
