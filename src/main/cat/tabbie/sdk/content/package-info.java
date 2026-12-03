/**
 * Content. An {@link Artifact} is one piece of provider-described content of
 * a family: a type of it a module registers, such as those a game's module
 * registers. Where a family's content goes is said by the
 * {@link cat.tabbie.sdk.moment.Install @Install} shapes nested in it, and
 * the {@link cat.tabbie.sdk.registry.Registry registry} reads them to
 * say where a family installs.
 *
 * <p>
 * Installing never writes to a Cat's files or launches processes; carrying it
 * out belongs to core. Relations to other content name catalog coordinates at
 * any level.
 */
package cat.tabbie.sdk.content;
