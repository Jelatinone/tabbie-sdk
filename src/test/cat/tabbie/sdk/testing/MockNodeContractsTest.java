package cat.tabbie.sdk.testing;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.tree.Address;
import cat.tabbie.sdk.tree.Describe;
import cat.tabbie.sdk.tree.Entry;
import cat.tabbie.sdk.tree.Lease;
import cat.tabbie.sdk.tree.Rule;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.tree.Source;
import cat.tabbie.sdk.tree.State;

class MockNodeContractsTest {

  private static final Source.File PROPERTIES = Source.of("server.properties", "motd=Hi\n");

  @Test
  void hold_laysOutFilesAndDirectories_andChildrenListThemInOrder() throws IOException {
    MockNode.Directory root = MockNode.root();

    root.hold(PROPERTIES).directory("world").hold(Source.of("level.dat", "level"));
    root.directory("logs").hold();

    assertEquals(List.of(root.file("server.properties"), root.directory("world"), root.directory("logs")),
        root.children());
    assertEquals(List.of(root.file("world", "level.dat")), root.directory("world").children());
    assertEquals(List.of(), root.directory("logs").children());
  }

  @Test
  void state_saysWhatIsAtEachPlace_andNothingLiesBeneathAFile() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);

    root.file("link").other();

    assertInstanceOf(State.Directory.class, root.state());
    assertInstanceOf(State.File.class, root.file("server.properties").state());
    assertInstanceOf(State.Other.class, root.file("link").state());
    assertInstanceOf(State.Absent.class, root.file("missing").state());
    assertInstanceOf(State.Absent.class, root.file("server.properties", "inside").state());
  }

  @Test
  void hold_refusesALayoutNoTreeHas() {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);

    assertThrows(IllegalArgumentException.class, () -> root.directory("server.properties").hold());
    assertThrows(IllegalArgumentException.class, () -> root.directory("server.properties", "inside").hold());
    assertThrows(IllegalArgumentException.class, root::other);
  }

  @Test
  void file_atItsDirectorysOwnPlace_isRefused() {
    MockNode.Directory root = MockNode.root();

    assertThrows(IllegalArgumentException.class, () -> root.file(Address.root()));
  }

  @Test
  void permissions_followThePlaceAbove_untilAPlaceDeclaresItsOwn() {
    MockNode.Directory root = MockNode.root();

    MockNode.Directory world = root.directory("world").hold().declare(Rule.Permission.READABLE);

    assertEquals(Set.of(Rule.Permission.values()), root.file("server.properties").permissions());
    assertEquals(Set.of(Rule.Permission.READABLE), world.file("level.dat").permissions());
  }

  @Test
  void views_ofOnePlace_areEqual_andSeeEachOthersWrites() throws IOException {
    MockNode.Directory root = MockNode.root();
    MockNode.File written = root.directory("config").file("a.json");
    MockNode.File seen = root.file("config", "a.json");

    try (Lease.Write lease = written.write()) {
      lease.replace(Source.of("a.json", "{}"));
    }

    assertEquals(written, seen);
    assertArrayEquals("{}".getBytes(UTF_8), seen.bytes());
  }

  @Test
  void bytes_readWhatTheFileHolds_throughAReadLease() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);

    byte[] read = root.file("server.properties").bytes();

    assertArrayEquals("motd=Hi\n".getBytes(UTF_8), read);
  }

  @Test
  void read_checksItsPermissionFirst_thenRefusesWhatIsntAFile() throws IOException {
    MockNode.Directory root = MockNode.root();
    root.directory("world").hold();
    root.directory("secret").hold().declare(Rule.Permission.EDITABLE);

    try (Lease.Read missing = root.file("missing").read();
        Lease.Read directory = root.file("world").read();
        Lease.Read hidden = root.file("secret", "missing").read()) {
      Refusal absent = assertThrows(Refusal.class, missing::size);
      Refusal occupied = assertThrows(Refusal.class, directory::size);
      Violation denied = assertThrows(Violation.class, hidden::size);

      assertEquals(new Reason.Place.Missing(Address.of("missing")), absent.reason());
      assertEquals(new Reason.Place.Occupied(Address.of("world"), new State.Directory()), occupied.reason());
      assertEquals(new Reason.Place.Denied(Address.of("secret", "missing"), Rule.Permission.READABLE),
          denied.reason());
    }
  }

  @Test
  void replace_createsTheFileAndTheDirectoriesAboveIt_whichStayWhenItIsDeleted() throws IOException {
    MockNode.Directory root = MockNode.root();
    MockNode.File level = root.file("worlds", "survival", "level.dat");

    Optional<Describe> before;
    try (Lease.Write lease = level.write()) {
      before = lease.replace(Source.of("level.dat", "level"));
      lease.delete();
    }

    assertEquals(Optional.empty(), before);
    assertInstanceOf(State.Absent.class, level.state());
    assertInstanceOf(State.Directory.class, root.directory("worlds", "survival").state());
  }

  @Test
  void replace_givesBackWhatItReplaced_andTheLeaseReadsItsOwnWrite() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);

    Describe before;
    byte[] read;
    try (Lease.Write lease = root.file("server.properties").write()) {
      before = lease.replace(Source.of("server.properties", "motd=Bye\n")).orElseThrow();
      read = lease.bytes();
    }

    assertTrue(before.agrees(PROPERTIES.describe()));
    assertArrayEquals("motd=Bye\n".getBytes(UTF_8), read);
  }

  @Test
  void replace_needsEditable_orCreatableWhereNothingIs_andChangesNothingWithout() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);
    root.file("server.properties").declare(Rule.Permission.READABLE);
    root.directory("config").hold().declare(Rule.Permission.READABLE, Rule.Permission.EDITABLE);

    try (Lease.Write existing = root.file("server.properties").write();
        Lease.Write created = root.file("config", "new.json").write()) {
      Violation edit = assertThrows(Violation.class, () -> existing.replace(Source.of("server.properties", "")));
      Violation create = assertThrows(Violation.class, () -> created.replace(Source.of("new.json", "{}")));

      assertEquals(new Reason.Place.Denied(Address.of("server.properties"), Rule.Permission.EDITABLE),
          edit.reason());
      assertEquals(new Reason.Place.Denied(Address.of("config", "new.json"), Rule.Permission.CREATABLE),
          create.reason());
    }
    assertArrayEquals(PROPERTIES.bytes(), root.file("server.properties").bytes());
    assertInstanceOf(State.Absent.class, root.file("config", "new.json").state());
  }

  @Test
  void replace_refusesAWayThatIsntClear() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);
    root.directory("logs").hold();
    root.directory("World").hold();

    try (Lease.Write onDirectory = root.file("logs").write();
        Lease.Write beneathFile = root.file("server.properties", "inside").write();
        Lease.Write byCase = root.file("world", "level.dat").write()) {
      Refusal directory = assertThrows(Refusal.class, () -> onDirectory.replace(Source.of("logs", "")));
      Refusal file = assertThrows(Refusal.class, () -> beneathFile.replace(Source.of("inside", "")));
      Refusal cased = assertThrows(Refusal.class, () -> byCase.replace(Source.of("level.dat", "")));

      assertEquals(new Reason.Place.Occupied(Address.of("logs"), new State.Directory()), directory.reason());
      assertEquals(Address.of("server.properties"),
          assertInstanceOf(Reason.Place.Occupied.class, file.reason()).at());
      assertEquals(new Reason.Place.Occupied(Address.of("world", "level.dat"), Address.of("World"),
          new State.Directory()), cased.reason());
    }
  }

  @Test
  void replace_refusesBytesThatDontMatchTheirDescription() throws IOException {
    MockNode.File copy = MockNode.root().file("copy.txt");

    try (Lease.Write lease = copy.write()) {
      Refusal refusal = assertThrows(Refusal.class, () -> lease.replace(new Lying()));

      assertInstanceOf(Reason.Content.Mismatch.class, refusal.reason());
    }
    assertInstanceOf(State.Absent.class, copy.state());
  }

  @Test
  void delete_givesBackWhatTheFileHeld_needsDeletable_andRefusesWhereNothingIs() throws IOException {
    MockNode.Directory root = MockNode.root().hold(PROPERTIES);
    root.directory("kept").hold(Source.of("a.txt", "a")).declare(Rule.Permission.READABLE);

    Describe deleted;
    try (Lease.Write lease = root.file("server.properties").write()) {
      deleted = lease.delete();
    }
    try (Lease.Write kept = root.file("kept", "a.txt").write();
        Lease.Write gone = root.file("server.properties").write()) {
      Violation denied = assertThrows(Violation.class, kept::delete);
      Refusal missing = assertThrows(Refusal.class, gone::delete);

      assertEquals(new Reason.Place.Denied(Address.of("kept", "a.txt"), Rule.Permission.DELETABLE), denied.reason());
      assertEquals(new Reason.Place.Missing(Address.of("server.properties")), missing.reason());
    }
    assertTrue(deleted.agrees(PROPERTIES.describe()));
  }

  @Test
  void close_againDoesNothing_andAnyOtherUseAfterwardThrows() throws IOException {
    Lease.Read lease = MockNode.root().hold(PROPERTIES).file("server.properties").read();

    lease.close();
    lease.close();

    assertThrows(IllegalStateException.class, lease::size);
    assertThrows(IllegalStateException.class, () -> lease.read(0, ByteBuffer.allocate(1)));
  }

  @Test
  void readLeases_shareTheirPlace() throws IOException {
    MockNode.File properties = MockNode.root().hold(PROPERTIES).file("server.properties");

    try (Lease.Read first = properties.read(); Lease.Read second = properties.read()) {
      assertEquals(first.size(), second.size());
    }
  }

  @Test
  void writeLease_holdsItsPlaceAlone_soAnotherLeaseWaitsUntilItCloses() throws Exception {
    MockNode.File properties = MockNode.root().hold(PROPERTIES).file("server.properties");
    CountDownLatch read = new CountDownLatch(1);
    Lease.Write writing = properties.write();

    Thread reader = Thread.ofVirtual().start(() -> {
      try (Lease.Read lease = properties.read()) {
        read.countDown();
      } catch (IOException exception) {
        throw new UncheckedIOException(exception);
      }
    });
    boolean readWhileWriting = read.await(200, MILLISECONDS);
    writing.close();
    boolean readOnceClosed = read.await(5, SECONDS);
    reader.join();

    assertFalse(readWhileWriting);
    assertTrue(readOnceClosed);
  }

  /**
   * A file whose description says other bytes than it holds.
   */
  private record Lying() implements Entry.File {

    @Override
    public Address address() {
      return Address.of("lying.txt");
    }

    @Override
    public Optional<Shape.Directory> parent() {
      return Optional.empty();
    }

    @Override
    public State state() {
      return new State.File(describe());
    }

    @Override
    public Describe describe() {
      return Describe.of("lying.txt", "said".getBytes(UTF_8), this);
    }

    @Override
    public Lease.Read read() {
      return Source.of("lying.txt", "held").read();
    }

    @Override
    public Lease.Write write() throws Refusal {
      throw new Refusal(new Reason.Place.Denied(address(), Rule.Permission.EDITABLE));
    }
  }
}
