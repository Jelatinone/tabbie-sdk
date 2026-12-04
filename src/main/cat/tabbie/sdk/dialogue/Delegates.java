package cat.tabbie.sdk.dialogue;

import cat.tabbie.sdk.failure.Refusal;

/**
 * Where {@link Dialogue.Delegate#current()} finds the delegate bound for the
 * work running now, and the delegate refusing every dialogue when none is.
 * It is a permanent part of dialogue, not a stand-in or a test helper: an
 * interface can't hold private state, and a field on {@link Dialogue.Delegate}
 * would be public, putting a scoped value in the SDK's API, which the SDK
 * keeps out of it. So the scoped value lives here, package-private, and
 * {@link Dialogue.Delegate#call} is the only way to bind it, as the runner
 * does for each Cat's work and the checks do for theirs.
 */
final class Delegates {

  /**
   * The delegate bound for the work running now.
   */
  static final ScopedValue<Dialogue.Delegate> CURRENT = ScopedValue.newInstance();

  /**
   * Refuses every dialogue, since nothing shows it here.
   */
  static final Dialogue.Delegate REFUSING = new Dialogue.Delegate() {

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

  private Delegates() {
  }
}
