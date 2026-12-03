/**
 * Choosing between contributors. A {@link Registrable registrable kind} says
 * which types a module may register. Each action's {@link Contributions}
 * choose between its contributors by precedence, answering a
 * {@link Contribution}: the contributors that concur, or those that clash.
 * The {@link cat.tabbie.sdk.registry.Registry registry} holds them. Choosing
 * retires in pass 6.1, and these with it.
 */
package cat.tabbie.sdk.meta.registry;
