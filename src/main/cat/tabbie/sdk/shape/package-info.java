/**
 * Shapes: the files and folders a registered type says something about,
 * declared as nested interfaces. {@link cat.tabbie.sdk.shape.Shaped} names a
 * shape's path and its kind, {@link cat.tabbie.sdk.shape.Tracked} and
 * {@link cat.tabbie.sdk.shape.Untracked} say how it is kept, and
 * {@link cat.tabbie.sdk.shape.Install} says the lock's files go there.
 *
 * <p>
 * What a shape says itself is read from its {@link cat.tabbie.sdk.code.Type}.
 * What follows from that is a {@link cat.tabbie.sdk.rule.Fact} each, given by
 * the rule beside it: the {@link cat.tabbie.sdk.shape.Path} it writes, what
 * it {@link cat.tabbie.sdk.shape.Redefined redefines} or
 * {@link cat.tabbie.sdk.shape.Added adds to}, what it is
 * {@link cat.tabbie.sdk.shape.Interpreted read as}, the patch it is one
 * {@link cat.tabbie.sdk.shape.Perpatch per}, whether it is
 * {@link cat.tabbie.sdk.shape.Kept kept}, and where it is
 * {@link cat.tabbie.sdk.shape.Located located}.
 */
package cat.tabbie.sdk.shape;
