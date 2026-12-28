/**
 * Tabbie's software development kit: the contracts that Tabbie's core, its
 * local executor, its command line, and third-party providers share. The SDK
 * describes catalogs, content, targets, and changes; it never writes to a
 * target installation, launches processes, or inspects a machine. Carrying out
 * its descriptions belongs to the consumer.
 *
 * <p>
 * The packages divide the SDK by concern:
 * <ul>
 * <li>{@link cat.tabbie.sdk.code}: code as tabbie reads it, alike while a
 * module compiles and once it loads</li>
 * <li>{@link cat.tabbie.sdk.rule}: facts about code, the rules they follow
 * from, which annotations and types name, and the ordinance interpreting
 * them</li>
 * <li>{@link cat.tabbie.sdk.registry}: registration, and the registry reading
 * every module's distributions, content families and shapes, reading each
 * declaration and checking it by the SDK's rules</li>
 * <li>{@link cat.tabbie.sdk.shape}: shapes, the files and folders a type says
 * something about</li>
 * <li>{@link cat.tabbie.sdk.moment}: the calls declarations act at, such as a
 * start, a build of a release's files and a parameter's changes, and
 * commands</li>
 * <li>{@link cat.tabbie.sdk.dialogue}: what work says and hears, such as a
 * question, a line for the game, or progress</li>
 * <li>{@link cat.tabbie.sdk.metatabbie}: what a Cat keeps and wears, such as
 * its saves</li>
 * <li>{@link cat.tabbie.sdk.modifier}: what is written beside a declaration to
 * say more of it, such as the bounds of a number</li>
 * <li>{@link cat.tabbie.sdk.content}: content, and the families it belongs
 * to</li>
 * <li>{@link cat.tabbie.sdk.distribution}: runtime families, how they start,
 * stop and hold, and the files their releases carry</li>
 * <li>{@link cat.tabbie.sdk.target}: game versions, the targets content is
 * installed on, and which targets a declaration applies to, read as
 * regions</li>
 * <li>{@link cat.tabbie.sdk.tree}: places in a tree, their leases and rules,
 * and addresses</li>
 * <li>{@link cat.tabbie.sdk.failure}: why work fails, and the violations and
 * refusals carrying the reason</li>
 * <li>{@link cat.tabbie.sdk.revision}: descriptions of change, the deferred
 * work that carries them out, and the workspaces it runs on, Home's or a
 * Cat's</li>
 * <li>{@link cat.tabbie.sdk.form}: shapes read in a format</li>
 * <li>{@link cat.tabbie.sdk.catalog}: providers, their projects, releases and
 * coordinates</li>
 * <li>{@link cat.tabbie.sdk.platform}: machines, the resources Cats take from
 * them, and executions</li>
 * </ul>
 *
 * <p>
 * Every package is exported to every module but {@code registry.processor},
 * which runs only in the compiler. A module declares what it adds with the
 * SDK's annotations, and puts the SDK on its processor path
 * to have those declarations checked, and its registration index written,
 * while it compiles. It exports every package holding a registered type,
 * since the registry calls a distribution's catalog through it, and declares
 * nothing else for core to find it. The compiler the processor runs
 * in is needed only then; the registry reads the same annotations at run
 * time. The SDK registers nothing itself, so it has no index.
 *
 * <p>
 * Lombok is a compile-time dependency only; consumers need no Lombok at
 * compile time or at run time. The SDK depends on Jackson alone: the JSON form
 * reads documents into Jackson's tree, so modules reading them compile and run
 * against Jackson too.
 */
module cat.tabbie.sdk {
  requires static java.compiler;
  requires static lombok;
  requires transitive tools.jackson.databind;

  exports cat.tabbie.sdk.catalog;
  exports cat.tabbie.sdk.code;
  exports cat.tabbie.sdk.content;
  exports cat.tabbie.sdk.dialogue;
  exports cat.tabbie.sdk.distribution;
  exports cat.tabbie.sdk.failure;
  exports cat.tabbie.sdk.form;
  exports cat.tabbie.sdk.metatabbie;
  exports cat.tabbie.sdk.modifier;
  exports cat.tabbie.sdk.moment;
  exports cat.tabbie.sdk.platform;
  exports cat.tabbie.sdk.registry;
  exports cat.tabbie.sdk.revision;
  exports cat.tabbie.sdk.rule;
  exports cat.tabbie.sdk.shape;
  exports cat.tabbie.sdk.target;
  exports cat.tabbie.sdk.tree;
}
