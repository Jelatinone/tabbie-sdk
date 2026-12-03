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
 * <li>{@link cat.tabbie.sdk.registry}: registration, and the registry reading
 * every module's distributions, content families, shapes and contributions,
 * reading each declaration and checking it by the SDK's rules</li>
 * <li>{@link cat.tabbie.sdk.meta.action}, {@link cat.tabbie.sdk.meta.attribute}
 * and {@link cat.tabbie.sdk.meta.registry}: actions, and choosing between
 * their contributors, until pass 6.1 retires them</li>
 * <li>{@link cat.tabbie.sdk.shape}: shapes, the files and folders a type says
 * something about</li>
 * <li>{@link cat.tabbie.sdk.moment}: the moments declarations act at, such as
 * where the lock's files are installed</li>
 * <li>{@link cat.tabbie.sdk.metatabbie}: what a Cat keeps and wears, such as
 * its Collars</li>
 * <li>{@link cat.tabbie.sdk.content}: content, and the families it belongs
 * to</li>
 * <li>{@link cat.tabbie.sdk.distribution}: runtime families, and the files
 * their releases carry</li>
 * <li>{@link cat.tabbie.sdk.target}: game versions, the targets content is
 * installed on, and which targets a declaration applies to</li>
 * <li>{@link cat.tabbie.sdk.tree}: places in a tree, their leases and rules,
 * and addresses</li>
 * <li>{@link cat.tabbie.sdk.failure}: why work fails, and the violations and
 * refusals carrying the reason</li>
 * <li>{@link cat.tabbie.sdk.revision}: descriptions of change, the deferred
 * work that carries them out, the plates it runs on, and the observer of what
 * happens</li>
 * <li>{@link cat.tabbie.sdk.form}: shapes read in a format</li>
 * <li>{@link cat.tabbie.sdk.catalog}: providers, their projects, releases and
 * coordinates</li>
 * <li>{@link cat.tabbie.sdk.platform}: machines, packages, toolchains and
 * executions</li>
 * </ul>
 *
 * <p>
 * Every package is exported to every module but {@code registry.processor},
 * which runs only in the compiler. A module declares what it contributes with
 * the SDK's annotations, and puts the SDK on its processor path
 * to have those declarations checked, and its registration index written,
 * while it compiles. It exports every package holding a contribution, and
 * declares nothing else for core to find it. The compiler the processors run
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
  exports cat.tabbie.sdk.content;
  exports cat.tabbie.sdk.distribution;
  exports cat.tabbie.sdk.failure;
  exports cat.tabbie.sdk.form;
  exports cat.tabbie.sdk.meta.action;
  exports cat.tabbie.sdk.meta.attribute;
  exports cat.tabbie.sdk.meta.registry;
  exports cat.tabbie.sdk.metatabbie;
  exports cat.tabbie.sdk.moment;
  exports cat.tabbie.sdk.platform;
  exports cat.tabbie.sdk.registry;
  exports cat.tabbie.sdk.revision;
  exports cat.tabbie.sdk.shape;
  exports cat.tabbie.sdk.target;
  exports cat.tabbie.sdk.tree;
}
