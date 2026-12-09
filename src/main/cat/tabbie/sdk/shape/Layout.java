package cat.tabbie.sdk.shape;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.moment.Install;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.target.Applies;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * How a shape is laid out, as its declaration says, worked out once by
 * {@link #of(Declaration.Type)} for both readers: its kind, its path and what
 * each placeholder in it stands for, how it is one per layer of a
 * {@link Coat} kind, whether it is kept, and the line summing it up. A type
 * that is no shape has no kind, and says nothing a shape says.
 *
 * <p>
 * Two walks work it out: up its {@link Declaration.Type#lineage() lineage},
 * and out through the types it is laid out inside. A layout is not a place in
 * a Cat: a shape's path may hold placeholders, so it has no address, and it
 * holds no state. Binding a shape's layout to a Cat, with each placeholder
 * filled in, gives its nodes.
 *
 * @param type      the type it lays out, as a reader sees it
 * @param kind      the kind of shape it is, or empty when it is no shape
 * @param written   its own path as written, empty when it keeps the path of
 *                  a shape it redefines, or has none
 * @param path      its own path, each part saying what its placeholder stands
 *                  for
 * @param located   its whole path from its root, the Cat's or its layer's:
 *                  the path of the shape it is laid out inside, then its own;
 *                  for a redefinition keeping its path, the redefined shape's
 * @param redefines the shapes it redefines: those it extends directly that
 *                  have a path
 * @param within    what it is laid out inside that is one per layer
 *                  already: a Coat kind, or else a shape one per layer
 * @param layering  how it is one per layer
 * @param kept      whether what is around it keeps it, and what decided it,
 *                  for when it says nothing itself
 * @param form      the type it reads: {@code F} in its own {@code Of<F>}, or
 *                  in that of a shape it extends
 * @param extension the extension its file has: its own strict one, a
 *                  redefined shape's, or its form's first
 */
public record Layout(
    @NonNull Declaration.Type type,
    @NonNull Optional<Kind> kind,
    @NonNull List<String> written,
    @NonNull Path path,
    @NonNull Path located,
    @NonNull List<Layout> redefines,
    @NonNull Optional<Layout> within,
    @NonNull Layering layering,
    @NonNull Kept kept,
    @NonNull Optional<Declaration.Type> form,
    @NonNull Optional<String> extension) {

  /**
   * Copies the path as written and the shapes it redefines.
   */
  public Layout {
    written = List.copyOf(written);
    redefines = List.copyOf(redefines);
  }

  /**
   * The four kinds of shape, by the interface each extends, and the one each
   * extends to be read in a form.
   */
  @AllArgsConstructor
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  public enum Kind {

    /**
     * One file.
     */
    FILE(Shaped.File.class, Shaped.File.Of.class),

    /**
     * One folder.
     */
    FOLDER(Shaped.Folder.class, Shaped.Folder.Of.class),

    /**
     * Every file its placeholder matches.
     */
    FILES(Shaped.Files.class, Shaped.Files.Of.class),

    /**
     * Every folder its placeholder matches.
     */
    FOLDERS(Shaped.Folders.class, Shaped.Folders.Of.class);

    Class<?> type;

    Class<?> read;

    /**
     * Whether a type is one of the kinds read in a form, the {@code Of} each
     * kind nests.
     *
     * @param qualified the type's canonical name
     * @return true when it is a kind's {@code Of}
     */
    public static boolean reads(@NonNull String qualified) {
      return Stream.of(values()).anyMatch(kind -> kind.read.getCanonicalName().equals(qualified));
    }

    /**
     * Whether a type is one of the kinds itself, or the {@code Of} one
     * nests, rather than a shape.
     *
     * @param qualified the type's canonical name
     * @return true when it is a kind or a kind's {@code Of}
     */
    public static boolean declares(@NonNull String qualified) {
      return Stream.of(values())
          .anyMatch(kind -> kind.type.getCanonicalName().equals(qualified) || kind.read.getCanonicalName()
              .equals(qualified));
    }

    /**
     * Whether a shape of this kind holds many nodes.
     *
     * @return true for Files and Folders
     */
    public boolean many() {
      return this == FILES || this == FOLDERS;
    }

    /**
     * Whether a shape of this kind is a folder.
     *
     * @return true for Folder and Folders
     */
    public boolean folder() {
      return this == FOLDER || this == FOLDERS;
    }

    /**
     * Names one node of this kind.
     *
     * @return {@code folder} for Folder and Folders, {@code file} otherwise
     */
    public String noun() {
      return folder() ? "folder" : "file";
    }

    /**
     * Names the kind as an author writes it.
     *
     * @return the kind, such as {@code Shaped.Files}
     */
    public String shown() {
      return String.format("Shaped.%s", type.getSimpleName());
    }
  }

  /**
   * What looks like a placeholder in a path: a word in braces.
   */
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}/]+)}");

  /**
   * What a placeholder in a path stands for.
   */
  public enum Stands {

    /**
     * The one node there, whatever it is called: {@value Shaped#NAME} in a
     * File or Folder.
     */
    ONE,

    /**
     * Each element's name, in a shape holding many: {@value Shaped#NAME} in
     * Files or Folders.
     */
    EACH,

    /**
     * A layer's name: a Coat kind's placeholder, such as {@code {world}}.
     */
    LAYER
  }

  /**
   * How a place is one per layer of a Coat kind.
   */
  public enum Layering {

    /**
     * Not at all: the Cat's, or its Coat's.
     */
    NONE,

    /**
     * A Coat kind's placeholder in one node's path, such as
     * <code>{world}_nether</code>: one node per layer.
     */
    NODE,

    /**
     * A Coat kind's placeholder in a list's path: one whole list per layer.
     */
    LIST,

    /**
     * {@code Of<K>}, a Coat kind {@code K}: each node it holds is a layer of
     * {@code K}, named by its {@value Shaped#NAME}.
     */
    EACH,

    /**
     * Inside a Coat kind or a shape one per layer, or redefining such a part:
     * part of each layer as it is.
     */
    PART
  }

  /**
   * One part of a path, and what its placeholder stands for.
   *
   * @param text   the part as written, such as <code>{world}_nether</code>
   * @param stands what its placeholder stands for, or empty for a plain name
   */
  public record Segment(@NonNull String text, @NonNull Optional<Stands> stands) {

    /**
     * Counts one placeholder in the part.
     *
     * @param placeholder the placeholder, such as {@value Shaped#NAME}
     * @return how many times the part holds it
     */
    public long count(@NonNull String placeholder) {
      return (text.length() - text.replace(placeholder, "").length()) / placeholder.length();
    }

    /**
     * Counts the placeholders in the part.
     *
     * @return how many there are
     */
    public long placeholders() {
      return PLACEHOLDER.matcher(text).results().count();
    }

    /**
     * Returns the layer this part names: the word in the Coat kind's
     * placeholder it holds.
     *
     * @return the word, such as {@code world}, or empty when it names none
     */
    public Optional<String> layer() {
      return PLACEHOLDER.matcher(text).results()
          .map(result -> result.group(1))
          .filter(word -> !Shaped.NAME.equals(String.format("{%s}", word)))
          .findFirst();
    }
  }

  /**
   * A path as declared: its parts in order, from the root it starts at. It
   * is not an {@link cat.tabbie.sdk.tree.Address Address}, which is exact,
   * since a part may hold a placeholder.
   *
   * @param segments the parts, empty for the root itself
   */
  public record Path(@NonNull List<Segment> segments) {

    /**
     * The root itself.
     */
    public static final Path ROOT = new Path(List.of());

    /**
     * Copies the parts.
     */
    public Path {
      segments = List.copyOf(segments);
    }

    /**
     * Whether this is the root itself.
     *
     * @return true when the path has no parts
     */
    public boolean root() {
      return segments.isEmpty();
    }

    /**
     * Shows the path as written.
     *
     * @return the path, such as <code>{world}_nether/region</code>, or
     *         {@code /} for the root
     */
    public String shown() {
      return root() ? "/" : String.join("/", segments.stream().map(Segment::text).toList());
    }
  }

  /**
   * Whether a declaration is kept, and why: what decided it when the
   * declaration itself says nothing.
   *
   * @param kept whether it is kept
   * @param why  what decided it, as a clause, such as
   *             {@code it's inside World, which is a Coat kind}
   */
  public record Kept(boolean kept, @NonNull String why) {
  }

  /**
   * Works out a type's layout, once.
   *
   * @param type the type, as a reader sees it
   * @return its layout
   */
  public static Layout of(@NonNull Declaration.Type type) {
    Optional<Kind> kind = Stream.of(Kind.values()).filter(each -> type.is(each.type)).findFirst();
    boolean many = kind.filter(Kind::many).isPresent();
    List<String> written = written(type);
    Path path = path(written, many);
    List<Layout> redefines = type.supertypes().stream().filter(Layout::placed).map(Layout::of).toList();
    Path located = path.root()
        ? redefines.stream().findFirst().map(Layout::located).orElse(Path.ROOT)
        : enclosing(type)
            .filter(each -> !each.is(Distribution.class) && !each.has(Registered.class))
            .map(Layout::of)
            .filter(each -> each.kind().isPresent())
            .map(each -> new Path(Stream.concat(each.located().segments().stream(), path.segments().stream())
                .toList()))
            .orElse(path);
    Optional<Declaration.Type> kindAround = around(type, Layout::coat);
    Optional<Declaration.Type> layerAround = around(type, Layout::perLayer);
    Layering layering;
    if (namesLayer(type)) {
      layering = many ? Layering.LIST : Layering.NODE;
    } else if (eachLayer(type)) {
      layering = Layering.EACH;
    } else {
      layering = partOfLayer(type) || layerAround.isPresent() ? Layering.PART : Layering.NONE;
    }
    Optional<Declaration.Type> form = form(type);
    Optional<String> extension = type.annotation(Shaped.class)
        .flatMap(each -> each.string("extension"))
        .or(() -> redefines.stream().map(Layout::extension).flatMap(Optional::stream).findFirst())
        .or(() -> extensions(form).stream().findFirst());
    return new Layout(type, kind, written, path, located, redefines,
        kindAround.or(() -> layerAround).map(Layout::of), layering, kept(type), form, extension);
  }

  /**
   * Whether it holds many nodes.
   *
   * @return true for Files and Folders
   */
  public boolean many() {
    return kind.filter(Kind::many).isPresent();
  }

  /**
   * Whether {@code @Install} is written on it: the lock's files for its owner
   * go here.
   *
   * @return true when it is
   */
  public boolean installed() {
    return type.has(Install.class);
  }

  /**
   * Whether it is kept: its own {@code @Tracked} or {@code @Untracked}, else
   * what is around it. Tracking is declared only, like {@code git add}.
   *
   * @return true when it is kept
   */
  public boolean tracked() {
    return type.has(Tracked.class) || !type.has(Untracked.class) && kept.kept();
  }

  /**
   * Whether it, or a type within it, is laid out: a shape, or a type marked
   * {@code @Shaped} or {@code @Install}.
   *
   * @return true when it or a type within it is
   */
  public boolean laid() {
    return kind.isPresent() || type.has(Shaped.class) || installed()
        || type.nested().stream().map(Layout::of).anyMatch(Layout::laid);
  }

  /**
   * Returns {@code F} as written in the {@code Of<F>} it extends itself, with
   * the annotations written on it.
   *
   * @return the type argument, or empty when it extends no {@code Of}
   */
  public Optional<Declaration.Use> reads() {
    return reads(type);
  }

  /**
   * Returns the extensions its form reads, the one Tabbie writes first.
   *
   * @return the extensions, empty when its form names none
   */
  public List<String> extensions() {
    return extensions(form);
  }

  /**
   * Whether each node it holds is a layer: it reads a Coat kind, itself or,
   * when it extends no {@code Of} itself, through a shape it extends.
   *
   * @return true when it does
   */
  public boolean eachLayer() {
    return eachLayer(type);
  }

  /**
   * Whether it is one per layer through what it extends: a Coat kind's part,
   * or a shape one per layer.
   *
   * @return true when it is
   */
  public boolean oneEach() {
    return oneEach(type);
  }

  /**
   * Returns the Coat kind it is one per layer of: the one its placeholder
   * names, the one it reads, or the one it is part of.
   *
   * @return the Coat kind, or empty when it is no layer's, or its placeholder
   *         names no Coat kind its owner's shapes read
   */
  public Optional<Declaration.Type> layer() {
    return switch (layering) {
      case NONE -> Optional.empty();
      case NODE, LIST -> named(type).flatMap(word -> worn(type).stream()
          .filter(each -> word.equals(word(each)))
          .findFirst());
      case EACH -> form;
      case PART -> within.flatMap(each -> coat(each.type()) ? Optional.of(each.type()) : each.layer());
    };
  }

  /**
   * Returns a Coat kind's placeholder, by which a path names each of its
   * layers: its simple name, its first letter lower case, in braces.
   *
   * @param coat the Coat kind
   * @return the placeholder, such as {@code {world}} for {@code World}
   */
  public static String placeholder(@NonNull Declaration.Type coat) {
    return String.format("{%s}", word(coat));
  }

  /**
   * Lists the Coat kinds a type's owner holds layers of: those read by the
   * shapes of the outermost type it is written in, and of what that type
   * extends, nested at any depth.
   *
   * @param type the type
   * @return the Coat kinds, each once
   */
  public static List<Declaration.Type> worn(@NonNull Declaration.Type type) {
    List<Declaration.Type> found = new ArrayList<>();
    type.outermost().lineage().forEach(each -> collect(each, found));
    return found;
  }

  /**
   * Shows what it is, where, and how it is kept, in one line, the same
   * whichever reader read it, such as
   * {@code Addon.Addons.Archives | files | addons/{each}.zip | none |
   * installed}.
   *
   * @return the summary
   */
  public String summary() {
    List<String> parts = new ArrayList<>();
    parts.add(type.display());
    parts.add(kind.map(each -> each.name().toLowerCase(Locale.ROOT)).orElse("-"));
    String where = located.shown();
    parts.add(kind.filter(each -> !each.folder()).flatMap(each -> extension)
        .filter(each -> !located.root())
        .map(each -> String.format("%s.%s", where, each))
        .orElse(where));
    parts.add(layering.name().toLowerCase(Locale.ROOT));
    parts.add(installed() ? "installed" : tracked() ? "kept" : "scratch");
    List<String> applies = new ArrayList<>();
    type.annotation(Applies.class).ifPresent(written -> {
      written.string("since").ifPresent(version -> applies.add(String.format("since %s", version)));
      written.string("before").ifPresent(version -> applies.add(String.format("before %s", version)));
      written.strings("environments").forEach(each -> applies.add(each.toLowerCase(Locale.ROOT)));
    });
    if (!applies.isEmpty()) {
      parts.add(String.join(", ", applies));
    }
    return String.join(" | ", parts);
  }

  /**
   * Returns a type's own path as {@code @Shaped} writes it.
   *
   * @param type the type
   * @return the path's parts, empty when it writes none
   */
  private static List<String> written(Declaration.Type type) {
    return type.annotation(Shaped.class).map(each -> each.strings("value")).orElse(List.of());
  }

  /**
   * Whether a type has a path: its own, or one it keeps from a shape it
   * extends.
   *
   * @param type the type
   * @return true when it has
   */
  private static boolean placed(Declaration.Type type) {
    return !written(type).isEmpty() || type.supertypes().stream().anyMatch(Layout::placed);
  }

  /**
   * Works out a type's own path, each part saying what its placeholder stands
   * for: a Coat kind's placeholder its layer's name, and {@value Shaped#NAME}
   * the one node there in a File or Folder, or each element's name in a list.
   *
   * @param written its path as written
   * @param many    whether it holds many nodes
   * @return its own path, the root when it writes none
   */
  private static Path path(List<String> written, boolean many) {
    return new Path(written.stream()
        .map(part -> new Segment(part, new Segment(part, Optional.empty()).layer().isPresent()
            ? Optional.of(Stands.LAYER)
            : part.contains(Shaped.NAME) ? Optional.of(many ? Stands.EACH : Stands.ONE) : Optional.empty()))
        .toList());
  }

  /**
   * Returns {@code F} as written in the {@code Of<F>} a type extends itself.
   *
   * @param type the type
   * @return the type argument, or empty when it extends no {@code Of}
   */
  private static Optional<Declaration.Use> reads(Declaration.Type type) {
    return type.extended().stream()
        .filter(use -> Kind.reads(use.qualified()) && !use.arguments().isEmpty())
        .map(use -> use.arguments().getFirst())
        .findFirst();
  }

  /**
   * Returns the type a type reads: {@code F} in its own {@code Of<F>}, or in
   * that of the first shape it extends that reads one.
   *
   * @param type the type
   * @return the form or Coat kind, or empty when it reads none
   */
  private static Optional<Declaration.Type> form(Declaration.Type type) {
    return reads(type).flatMap(Declaration.Use::type)
        .or(() -> type.supertypes().stream().map(Layout::form).flatMap(Optional::stream).findFirst());
  }

  /**
   * Returns the extensions a form reads.
   *
   * @param form the form, or empty for none
   * @return the extensions, the one Tabbie writes first, empty when it names
   *         none
   */
  private static List<String> extensions(Optional<Declaration.Type> form) {
    return form.flatMap(each -> each.annotation(Form.Extension.class))
        .map(each -> each.strings("value"))
        .orElse(List.of());
  }

  /**
   * Whether a type is a Coat kind: one extending {@link Coat}.
   *
   * @param type the type
   * @return true when it is
   */
  private static boolean coat(Declaration.Type type) {
    return type.is(Coat.class) && !type.isExactly(Coat.class);
  }

  /**
   * Returns the word a Coat kind's placeholder holds: its simple name, its
   * first letter lower case.
   *
   * @param coat the Coat kind
   * @return the word, such as {@code world}
   */
  private static String word(Declaration.Type coat) {
    String name = coat.name();
    return String.format("%s%s", name.substring(0, 1).toLowerCase(Locale.ROOT), name.substring(1));
  }

  /**
   * Returns the layer a type's path, or the path of anything in its lineage,
   * names with a Coat kind's placeholder.
   *
   * @param type the type
   * @return the placeholder's word, or empty when none is written
   */
  private static Optional<String> named(Declaration.Type type) {
    return type.lineage().stream()
        .flatMap(each -> written(each).stream())
        .map(part -> new Segment(part, Optional.empty()).layer())
        .flatMap(Optional::stream)
        .findFirst();
  }

  /**
   * Whether a type's path, or the path of anything in its lineage, names a
   * layer with a Coat kind's placeholder.
   *
   * @param type the type
   * @return true when it does
   */
  private static boolean namesLayer(Declaration.Type type) {
    return named(type).isPresent();
  }

  /**
   * Whether each node a type holds is a layer: it reads a Coat kind, itself
   * or, when it extends no {@code Of} itself, through a type it extends.
   *
   * @param type the type
   * @return true when it does
   */
  private static boolean eachLayer(Declaration.Type type) {
    return reads(type).flatMap(Declaration.Use::type).map(Layout::coat)
        .orElseGet(() -> type.supertypes().stream().anyMatch(Layout::eachLayer));
  }

  /**
   * Whether a type is one per layer by itself: it names a layer, or each node
   * it holds is one.
   *
   * @param type the type
   * @return true when it is
   */
  private static boolean perLayer(Declaration.Type type) {
    return namesLayer(type) || eachLayer(type);
  }

  /**
   * Whether a type is a Coat kind's own part, or redefines one.
   *
   * @param type the type
   * @return true when it is
   */
  private static boolean partOfLayer(Declaration.Type type) {
    return around(type, Layout::coat).isPresent()
        || type.supertypes().stream().filter(Layout::placed).anyMatch(Layout::partOfLayer);
  }

  /**
   * Whether a type is one per layer through what it extends: a Coat kind's
   * part, or a shape one per layer.
   *
   * @param type the type
   * @return true when it is
   */
  private static boolean oneEach(Declaration.Type type) {
    return type.supertypes().stream()
        .anyMatch(each -> partOfLayer(each) || namesLayer(each) || oneEach(each));
  }

  /**
   * Collects the Coat kinds the shapes nested in a type read, at any depth.
   *
   * @param type  the type
   * @param found the Coat kinds found so far
   */
  private static void collect(Declaration.Type type, List<Declaration.Type> found) {
    for (Declaration.Type each : type.nested()) {
      reads(each).flatMap(Declaration.Use::type)
          .filter(Layout::coat)
          .filter(read -> found.stream().noneMatch(seen -> seen.qualified().equals(read.qualified())))
          .ifPresent(found::add);
      collect(each, found);
    }
  }

  /**
   * Decides whether a type is kept when it says nothing itself: the nearest
   * type in its lineage that says, else the nearest type it is laid out
   * inside that says, else kept only as part of each layer.
   *
   * @param type the type
   * @return whether it is kept, and what decided it
   */
  private static Kept kept(Declaration.Type type) {
    Optional<Kept> extended = type.lineage().stream()
        .skip(1)
        .filter(each -> each.has(Tracked.class) || each.has(Untracked.class))
        .findFirst()
        .map(each -> each.has(Tracked.class)
            ? new Kept(true, String.format("it extends %s, which is tracked", each.display()))
            : new Kept(false, String.format("it extends %s, which is untracked", each.display())));
    Optional<Kept> inside = extended.isPresent()
        ? extended
        : around(type, each -> coat(each) || namesLayer(each) || each.has(Tracked.class)
            || each.has(Untracked.class))
            .map(each -> {
              String display = each.display();
              if (coat(each)) {
                return new Kept(true, String.format("it's inside %s, which is a Coat kind", display));
              }
              if (namesLayer(each)) {
                return new Kept(true, String.format("it's inside %s, which is one per layer", display));
              }
              return each.has(Tracked.class)
                  ? new Kept(true, String.format("it's inside %s, which is tracked", display))
                  : new Kept(false, String.format("it's inside %s, which is untracked", display));
            });
    if (inside.isPresent()) {
      return inside.get();
    }
    return namesLayer(type) || oneEach(type) || eachLayer(type)
        ? new Kept(true, "it's part of each layer")
        : new Kept(false, "nothing around it is kept");
  }

  /**
   * Returns the type a type is laid out inside: the one {@code @Shaped(in)}
   * names, or else the one it is written in.
   *
   * @param type the type
   * @return the type it is inside, or empty for a top-level type
   */
  private static Optional<Declaration.Type> enclosing(Declaration.Type type) {
    return type.annotation(Shaped.class)
        .flatMap(each -> each.types("in").stream().findFirst())
        .filter(each -> !each.isExactly(Shaped.class))
        .or(type::enclosing);
  }

  /**
   * Walks out through the types a type is laid out inside, nearest first, to
   * the first that passes a test.
   *
   * @param type the type
   * @param test the test
   * @return the nearest type around it passing the test, or empty when none
   *         does
   */
  private static Optional<Declaration.Type> around(Declaration.Type type, Predicate<Declaration.Type> test) {
    return Stream.iterate(enclosing(type), Optional::isPresent, each -> enclosing(each.get()))
        .map(Optional::get)
        .filter(test)
        .findFirst();
  }
}
