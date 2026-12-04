/**
 * Runtime families, and the files their releases carry. A {@link Distribution}
 * is a family, such as the vanilla game, a mod loader, or a plugin server: an
 * interface a module registers by its {@link Identity}, never
 * instantiated, related to others by what it extends, such as the base every
 * distribution of a game extends, which gives them the shapes they share. A
 * {@link Component} is one file of a distribution's release, installed
 * where its distribution's {@link cat.tabbie.sdk.moment.Install @Install}
 * shape says.
 *
 * <p>
 * Installing a component captures only its own content: it never downloads
 * runtimes, runs other installers, or starts processes. How a Cat starts,
 * stops and holds its saving is its distribution's to say, with its
 * {@link Start}, {@link Stop}, {@link Hold} and {@link Resume}; carrying it out
 * belongs to core.
 */
package cat.tabbie.sdk.distribution;

import cat.tabbie.sdk.catalog.Identity;
