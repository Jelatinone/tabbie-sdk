/**
 * Descriptions of change, and the deferred work that carries them out. An
 * {@link Image} describes one change to a file beneath a root: its existence,
 * or its content by a {@link Revision}, a {@link Revision.Swap swap} of the
 * whole content or a {@link Revision.Diff diff} of positioned {@link Hunk}s.
 * Images compose and reduce, and each has a preimage that undoes it, all
 * without touching a filesystem. An {@link Intermediate} is unevaluated work
 * that performs its effects only when collapsed on a {@link Workspace}.
 *
 * <p>
 * Exposing an image carries its change out on a workspace, after checking that
 * its file still holds what the image was described from; steps reach their
 * files through the same workspace. Both report a {@link Scrutiny}: a pass, or
 * a failure with the reason a check gave. Whether that work rehearses or acts
 * depends only on the workspace: a rehearsal's lays an overlay over its root,
 * and an acting one reaches the root itself. Its kind says which root that is,
 * Home or a Cat. What work says meanwhile, such as a transfer's progress, it
 * sends as {@link cat.tabbie.sdk.dialogue.Dialogue.Progress dialogue}.
 * Revisions describe files, not the machine.
 */
package cat.tabbie.sdk.revision;
