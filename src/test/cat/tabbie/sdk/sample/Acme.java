package cat.tabbie.sdk.sample;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.registry.Registered;

/**
 * A sample game's base, registered as {@code acme:base}, for the SDK's own
 * tests: what a game module's base is, with nothing of any one game. Its
 * versions are {@link AcmeVersion}s. The tests' own processor lists it in their
 * registration index, as a module's processor lists its types.
 */
@Catalog(AcmeVersion.class)
@Registered("acme:base")
public interface Acme extends Distribution {
}
