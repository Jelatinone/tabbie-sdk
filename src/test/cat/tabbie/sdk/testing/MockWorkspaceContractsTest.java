package cat.tabbie.sdk.testing;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Set;

import cat.tabbie.sdk.revision.Image;
import cat.tabbie.sdk.revision.Workspace;
import cat.tabbie.sdk.tree.Rule;
import cat.tabbie.sdk.tree.Source;

class MockWorkspaceContractsTest {

  @Test
  void eachKind_isTheWorkspaceKindItStandsFor() {
    Workspace home = MockWorkspace.Home.over(MockNode.root());
    Workspace cat = MockWorkspace.Cat.over(MockNode.root());

    assertInstanceOf(Workspace.Home.class, home);
    assertFalse(home instanceof Workspace.Cat);
    assertInstanceOf(Workspace.Cat.class, cat);
    assertFalse(cat instanceof Workspace.Home);
  }

  @Test
  void over_keepsItsRoot_andGivesNewScratchSpaceAllowingEverything() {
    MockNode.Directory root = MockNode.root().declare(Rule.Permission.READABLE);

    MockWorkspace.Cat workspace = MockWorkspace.Cat.over(root);

    assertEquals(root, workspace.root());
    assertNotEquals(root.tree(), workspace.scratch().tree());
    assertEquals(Set.of(Rule.Permission.values()), workspace.scratch().file("work.tmp").permissions());
  }

  @Test
  void workspace_isOverTheRootOfATree() {
    MockNode.Directory world = MockNode.root().directory("world");

    assertThrows(IllegalArgumentException.class, () -> new MockWorkspace.Cat(world, MockNode.root()));
    assertThrows(IllegalArgumentException.class, () -> new MockWorkspace.Home(MockNode.root(), world));
  }

  @Test
  void imageExposedOnIt_changesItsTree() throws IOException {
    MockWorkspace.Cat workspace = MockWorkspace.Cat.over(MockNode.root());

    for (Image<?> image : workspace.root().directory("config").receive(Source.of("motd.txt", "hello"))) {
      image.expose(workspace).orElseThrow();
    }

    assertArrayEquals("hello".getBytes(UTF_8), workspace.root().file("config", "motd.txt").bytes());
  }
}
