package cat.tabbie.sdk.platform;

/**
 * Something a Cat takes from the {@link Machine} running it, for as long as it
 * runs. As a parameter's type, a resource looks after itself, with nothing
 * written by the author: it claims itself before each start and releases
 * itself after any end, with hooks of its own.
 *
 * <p>
 * Core's machines handle each kind of resource, so the kinds are sealed: a
 * new one doesn't compile until every machine handles it.
 */
public sealed interface Resource permits Port {
}
