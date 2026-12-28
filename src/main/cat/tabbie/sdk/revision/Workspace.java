package cat.tabbie.sdk.revision;

import cat.tabbie.sdk.tree.Node;
import lombok.NonNull;

/**
 * What work is carried out on: the files beneath a root, and scratch space.
 * Every effect of an {@link Intermediate} and every {@link Image} goes through
 * a workspace, so the same work rehearses or acts depending only on the
 * workspace it is given. Its kind says which root it is: {@link Home Home},
 * kept once for every Cat on the machine, such as for what catalogs fetch and
 * download, or a {@link Cat Cat}'s running copy. Work is collapsed or exposed
 * on one workspace at a time, so no work spans two roots: an install is a
 * download on Home, then images on the Cat, carried out one after the other.
 *
 * <p>
 * Work reaches files only through the {@link Node nodes} of the workspace's
 * {@link #root() root} and {@link #scratch() scratch} trees and the
 * {@link cat.tabbie.sdk.tree.Lease leases} they grant. The workspace
 * implements every node as a view of its own files, so its trees show each
 * change as it is carried out. The root's nodes report the
 * {@link cat.tabbie.sdk.tree.Rule rules} core composed for it, and its leases
 * check them again when they carry a change out; scratch space allows
 * everything. How a workspace excludes other work while a lease is open is its
 * own choice.
 *
 * <p>
 * A workspace for acting reaches the real files beneath its root. One for
 * rehearsing lays an overlay over them, so writes land elsewhere and later
 * reads see them. Scratch space is part of neither: it is a real directory
 * that lives as long as one collapse. Core implements both, for both roots.
 * What work says as it goes, such as a transfer's progress, it sends as
 * {@link cat.tabbie.sdk.dialogue.Dialogue.Progress dialogue}.
 *
 * @apiNote A workspace is caller-owned and shared by every step of the work it
 *          is given to. Implementations used by work that runs in parallel
 *          must be thread-safe. Work holds a lease on a path at most once at a
 *          time, and must not hold leases it would wait on in different
 *          orders.
 */
public sealed interface Workspace permits Workspace.Home, Workspace.Cat {

  /**
   * Returns the directory standing for the root the work changes.
   *
   * @return the root, at the root address
   */
  @NonNull
  Node.Directory root();

  /**
   * Returns scratch space for the temporary work of one collapse, removed when
   * it ends.
   *
   * @return the scratch directory, at the root address
   */
  @NonNull
  Node.Directory scratch();

  /**
   * Home's workspace, whose root is Home: what the machine keeps once for every
   * Cat, such as what catalogs fetch and download.
   */
  non-sealed interface Home extends Workspace {
  }

  /**
   * A Cat's workspace, whose root is the Cat's running copy.
   */
  non-sealed interface Cat extends Workspace {
  }
}
