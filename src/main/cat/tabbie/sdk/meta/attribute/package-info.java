/**
 * What choosing reads from {@link cat.tabbie.sdk.target.Applies Applies}
 * declarations: each declaration as a {@link Region}, a contribution's
 * regions together as its {@link Conditions}, and the {@link Subject} a
 * contribution acts on. Declarations nest element by element: a method's own
 * within its type's, within each enclosing type's outwards, each taking what
 * it leaves out from the one enclosing it. The processors read them while a
 * module compiles, and the registry reads the same records from the same
 * annotations when it loads the module. Choosing retires in pass 6.1, and
 * these with it.
 */
package cat.tabbie.sdk.meta.attribute;
