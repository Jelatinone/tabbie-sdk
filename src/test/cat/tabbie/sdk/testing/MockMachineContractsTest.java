package cat.tabbie.sdk.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.platform.Machine;
import cat.tabbie.sdk.platform.Port;
import cat.tabbie.sdk.target.Platform;

class MockMachineContractsTest {

  private static final Platform LINUX = new Platform(Platform.Kernel.LINUX, Platform.Architecture.X_64);

  @Test
  void claim_writesDownEachResource_inOrder() throws IOException {
    MockMachine machine = MockMachine.on(LINUX);

    machine.claim(new Port(25565, Port.Protocol.TCP));
    machine.claim(new Port(25575, Port.Protocol.TCP));

    assertEquals(List.of(new Port(25565, Port.Protocol.TCP), new Port(25575, Port.Protocol.TCP)), machine.claimed());
  }

  @Test
  void claim_ofAResourceSomethingElseHolds_isDeclined_andNotWrittenDown() {
    MockMachine machine = MockMachine.on(LINUX).holding(new Port(25565, Port.Protocol.TCP));

    Refusal refusal = assertThrows(Refusal.class, () -> machine.claim(new Port(25565, Port.Protocol.TCP)));

    assertEquals(new Reason.Declined("Port 25565/TCP is held by something else."), refusal.reason());
    assertEquals(List.of(), machine.claimed());
  }

  @Test
  void heldPort_isHeldForItsProtocol_soTheOtherMayBeClaimed() throws IOException {
    MockMachine machine = MockMachine.on(LINUX).holding(new Port(19132, Port.Protocol.UDP));

    machine.claim(new Port(19132, Port.Protocol.TCP));

    assertEquals(List.of(new Port(19132, Port.Protocol.TCP)), machine.claimed());
  }

  @Test
  void run_bindsTheMachine_forWorkAskingWhereItRuns() throws IOException {
    MockMachine machine = MockMachine.on(LINUX);

    Platform platform = machine.run(() -> Machine.current().platform());

    assertEquals(LINUX, platform);
  }
}
