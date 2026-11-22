/**
 * Shapes read in a format. A {@link Form} is one shape read in its format,
 * made by a {@link Form.Factory} through
 * {@link cat.tabbie.sdk.tree.Shape#as(Form.Factory) Shape#as}, and refusing
 * with a {@link cat.tabbie.sdk.failure.Reason.Content Content} reason when the
 * shape is not in it. The SDK ships the general forms: {@link Text}, the line
 * view a revision's diff reads through, {@link Json} documents, and
 * {@link Archive} archives, read as the directory of entries they hold. Typed
 * documents, such as a pack's manifest, extend {@link Json} in the modules
 * that read them, and other formats live there too.
 */
package cat.tabbie.sdk.form;
