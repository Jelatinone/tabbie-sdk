package cat.tabbie.sdk.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import cat.tabbie.sdk.dialogue.Dialogue;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;

class MockDelegateContractsTest {

  @Test
  void deliver_writesDownEachDialogue_inTheOrderSent() throws IOException {
    MockDelegate delegate = MockDelegate.consenting();

    delegate.run(() -> {
      Dialogue.input("save-off").send();
      Dialogue.progress("world.zip", 1, 2, Dialogue.Progress.Unit.FILE).send();
      return null;
    });

    assertEquals(List.of(Dialogue.input("save-off"), Dialogue.progress("world.zip", 1, 2,
        Dialogue.Progress.Unit.FILE)), delegate.said());
  }

  @Test
  void question_isAnsweredWithTheChosenChoice_andConsentingPicksTheFirst() throws IOException {
    Dialogue.Question<Dialogue.Consent> question = Dialogue.consent("Do you accept the license?");

    Dialogue.Consent consented = MockDelegate.consenting().run(question::send);
    Dialogue.Consent declined = MockDelegate.answering(1, "").run(question::send);

    assertEquals(Dialogue.Consent.YES, consented);
    assertEquals(Dialogue.Consent.NO, declined);
  }

  @Test
  void question_withoutTheChosenChoice_isRefused() {
    MockDelegate delegate = MockDelegate.answering(2, "");

    Refusal refusal = assertThrows(Refusal.class, () -> delegate.run(Dialogue.consent("Accept?")::send));

    assertInstanceOf(Reason.Declined.class, refusal.reason());
  }

  @Test
  void await_hearsTheGivenLine() throws IOException {
    MockDelegate delegate = MockDelegate.answering(0, "[Server thread/INFO]: Saved the game");

    String heard = delegate.run(Dialogue.await("Saved the game", java.time.Duration.ofSeconds(5))::send);

    assertEquals("[Server thread/INFO]: Saved the game", heard);
  }

  @Test
  void choice_isAnIndex_soANegativeOneIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> MockDelegate.answering(-1, ""));
  }
}
