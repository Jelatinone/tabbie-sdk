package cat.tabbie.sdk.testing;

import cat.tabbie.sdk.revision.Workspace;
import lombok.NonNull;

/**
 * A workspace over trees held in memory, for tests: one for its root and one
 * for scratch space, each a {@link MockNode.Directory}. It acts rather than
 * rehearses, so work carried out on it changes its trees, which a test then
 * reads through their nodes. Each kind is the {@link Workspace} kind it stands
 * for, so it says which root it is, as a real workspace does.
 */
public sealed interface MockWorkspace permits MockWorkspace.Home, MockWorkspace.Cat {

  /**
   * Returns the directory standing for the root the work changes.
   *
   * @return the root, at the root address
   */
  @NonNull
  MockNode.Directory root();

  /**
   * Returns the directory standing for scratch space.
   *
   * @return scratch space's root, at the root address
   */
  @NonNull
  MockNode.Directory scratch();

  /**
   * Checks that each directory a workspace is over stands at the root
   * address.
   *
   * @param directories the root and scratch space
   * @throws IllegalArgumentException when one doesn't
   */
  static void validate(MockNode.Directory @NonNull... directories) {
    for (MockNode.Directory directory : directories) {
      if (!directory.address().isRoot()) {
        throw new IllegalArgumentException(String.format(
            "A workspace is over the root of a tree, not %s.", directory.address().shown()));
      }
    }
  }

  /**
   * Home's workspace, such as for a catalog's download.
   *
   * @param root    the directory standing for Home
   * @param scratch the directory standing for scratch space
   */
  record Home(@NonNull MockNode.Directory root, @NonNull MockNode.Directory scratch)
      implements MockWorkspace, Workspace.Home {

    /**
     * Checks both stand at the root address.
     *
     * @throws IllegalArgumentException when one doesn't
     */
    public Home {
      MockWorkspace.validate(root, scratch);
    }

    /**
     * Gives Home's workspace over a tree, with new scratch space, which
     * allows everything.
     *
     * @param root the directory standing for Home
     * @return the workspace
     */
    public static MockWorkspace.Home over(@NonNull MockNode.Directory root) {
      return new MockWorkspace.Home(root, MockNode.root());
    }
  }

  /**
   * A Cat's workspace, such as for an image's change.
   *
   * @param root    the directory standing for the Cat's running copy
   * @param scratch the directory standing for scratch space
   */
  record Cat(@NonNull MockNode.Directory root, @NonNull MockNode.Directory scratch)
      implements MockWorkspace, Workspace.Cat {

    /**
     * Checks both stand at the root address.
     *
     * @throws IllegalArgumentException when one doesn't
     */
    public Cat {
      MockWorkspace.validate(root, scratch);
    }

    /**
     * Gives a Cat's workspace over a tree, with new scratch space, which
     * allows everything.
     *
     * @param root the directory standing for the Cat's running copy
     * @return the workspace
     */
    public static MockWorkspace.Cat over(@NonNull MockNode.Directory root) {
      return new MockWorkspace.Cat(root, MockNode.root());
    }
  }
}
