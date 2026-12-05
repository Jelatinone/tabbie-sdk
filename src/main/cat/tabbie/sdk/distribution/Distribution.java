package cat.tabbie.sdk.distribution;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.target.Applies;

/**
 * A runtime family, such as the vanilla game, a mod loader or a plugin server,
 * declared as an interface that is never instantiated. It is the root of a
 * Cat: the {@link cat.tabbie.sdk.shape.Shaped shapes} nested in it are paths
 * from the Cat's folder, and its build goes where its
 * {@link cat.tabbie.sdk.moment.Install @Install} shape says. What content it
 * supports follows from each content family's install shapes, which the
 * {@link cat.tabbie.sdk.registry.Registry registry} reads. Version resolution,
 * installation conflicts, filesystem observations and deployment belong to
 * core.
 *
 * <p>
 * Every interface extending this one that a module
 * {@link Registered registers} is a distribution, named by its {@link Identity}:
 * Fabric is {@code minecraft-java:fabric}. What a distribution extends is what
 * it is related to, so the base every distribution of a game extends, such as
 * {@code minecraft-java:base}, names all of them at once wherever
 * {@link Applies} names distributions. Any module can add distributions of its
 * own, and the registry lists every registered one.
 *
 * <p>
 * A distribution's environments are those of the nearest type-level
 * {@link Applies#environments()} up what it extends, or every environment when
 * none says. Its versions are read by the line the nearest {@link Catalog} up
 * what it extends names.
 */
@Ruled(Coat.Outfit.Check.class)
public interface Distribution {
}
