package cat.tabbie.sdk.shape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.moment.Install;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registered;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * How a shape is laid out, as its declaration says, worked out once for both
 * readers: its kind, its path and what each {@code %s} in it stands for, how
 * it is one per Collar, whether it is kept, and the line summing it up. A
 * declaration that is no shape has no kind, and says nothing a shape says.
 *
 * <p>
 * A layout is not a place in a Cat: a shape's path may hold {@code %s}, so it
 * has no address, and it holds no state. Binding a shape's layout to a Cat,
 * with each {@code %s} filled in, gives its nodes.
 *
 * @param declaration the shape's declaration
 */
public record Layout(@NonNull Declaration declaration) {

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
     * Every file its {@code %s} matches.
     */
    FILES(Shaped.Files.class, Shaped.Files.Of.class),

    /**
     * Every folder its {@code %s} matches.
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
   * What a {@code %s} in a path stands for.
   */
  public enum Stands {

    /**
     * The one node there, whatever it is called.
     */
    ONE,

    /**
     * Each element's name, in a shape holding many.
     */
    EACH,

    /**
     * The Collar's name.
     */
    COLLAR
  }

  /**
   * How a place is one per Collar.
   */
  public enum Collaring {

    /**
     * Not at all: the Cat's, or its Coat's.
     */
    NONE,

    /**
     * {@code @Collared} on one node: one node per Collar.
     */
    NODE,

    /**
     * {@code @Collared} on a list: one whole list per Collar.
     */
    LIST,

    /**
     * {@code Of<@Collared F>}: each element a different Collar's.
     */
    EACH,

    /**
     * Inside a Collar or a collared shape, or redefining such a part: part of
     * each Collar as it is.
     */
    PART
  }

  /**
   * One part of a path, and what its {@code %s} stands for.
   *
   * @param text   the part as written, such as {@code %s_caves}
   * @param stands what its {@code %s} stands for, or empty for a plain name
   */
  public record Segment(@NonNull String text, @NonNull Optional<Stands> stands) {

    /**
     * Shows the part with its {@code %s} named for what it stands for.
     *
     * @return the part, such as <code>{collar}_caves</code>
     */
    public String shown() {
      return stands.map(each -> text.replace("%s", String.format("{%s}", each.name().toLowerCase(Locale.ROOT))))
          .orElse(text);
    }

    /**
     * Counts the {@code %s} in the part.
     *
     * @return how many there are
     */
    public long wildcards() {
      return (text.length() - text.replace("%s", "").length()) / 2;
    }
  }

  /**
   * A path as declared: its parts in order, from the root it starts at. It
   * is not an {@link cat.tabbie.sdk.tree.Address Address}, which is exact,
   * since a part may hold {@code %s}.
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
     * Shows the path with each {@code %s} named for what it stands for.
     *
     * @return the path, such as <code>{collar}_caves/region</code>, or
     *         {@code /} for the root
     */
    public String shown() {
      return root() ? "/" : String.join("/", segments.stream().map(Segment::shown).toList());
    }
  }

  /**
   * Whether a declaration is kept, and why: what decided it when the
   * declaration itself says nothing.
   *
   * @param kept whether it is kept
   * @param why  what decided it, as a clause, such as
   *             {@code it's inside World, which is a Collar}
   */
  public record Kept(boolean kept, @NonNull String why) {
  }

  /**
   * Returns its kind.
   *
   * @return the kind of shape it is, or empty when it is no shape
   */
  public Optional<Kind> kind() {
    return Stream.of(Kind.values()).filter(kind -> type().is(kind.type)).findFirst();
  }

  /**
   * Whether it holds many nodes.
   *
   * @return true for Files and Folders
   */
  public boolean many() {
    return kind().filter(Kind::many).isPresent();
  }

  /**
   * Whether it, or a type within it, is laid out or worn: a shape, a type
   * marked {@code @Shaped} or {@code @Install}, or an outfit.
   *
   * @return true when it or a type within it is
   */
  public boolean laid() {
    return kind().isPresent() || type().has(Shaped.class) || installed() || declaration.outfit()
        || type().nested().stream().map(Layout::of).anyMatch(Layout::laid);
  }

  /**
   * Whether {@code @Install} is written on it: the lock's files for its owner
   * go here.
   *
   * @return true when it is
   */
  public boolean installed() {
    return type().has(Install.class);
  }

  /**
   * Whether it is kept: its own {@code @Tracked} or {@code @Untracked}, else
   * what is around it. Tracking is declared only, like {@code git add}.
   *
   * @return true when it is kept
   */
  public boolean tracked() {
    return type().has(Tracked.class) || !type().has(Untracked.class) && around().kept();
  }

  /**
   * Returns how it is one per Collar.
   *
   * @return how, {@link Collaring#NONE} when it is the Cat's
   */
  public Collaring collaring() {
    if (collaredInLineage()) {
      return many() ? Collaring.LIST : Collaring.NODE;
    }
    if (eachCollared()) {
      return Collaring.EACH;
    }
    return partOfCollar() || collaredAround().isPresent() ? Collaring.PART : Collaring.NONE;
  }

  /**
   * Returns the Collar it is laid out inside.
   *
   * @return the Collar, or empty when it is inside none
   */
  public Optional<Layout> collarAround() {
    return outer(Layout::collar);
  }

  /**
   * Returns its whole path from its root: the path of the shape it is laid
   * out inside, then its own; for a redefinition keeping its path, the
   * redefined shape's.
   *
   * @return the path from its root, the Cat's or its Collar's
   */
  public Path located() {
    Path own = path();
    if (own.root()) {
      return redefines().stream().findFirst().map(Layout::located).orElse(Path.ROOT);
    }
    List<Segment> all = new ArrayList<>(parent().map(Layout::located).orElse(Path.ROOT).segments());
    all.addAll(own.segments());
    return new Path(all);
  }

  /**
   * Returns {@code F} as written in the {@code Of<F>} it extends itself, with
   * the annotations written on it, such as {@code @Collared}.
   *
   * @return the type argument, or empty when it extends no {@code Of}
   */
  public Optional<Declaration.Use> reads() {
    return type().extended().stream()
        .filter(use -> Kind.reads(use.qualified()) && !use.arguments().isEmpty())
        .map(use -> use.arguments().getFirst())
        .findFirst();
  }

  /**
   * Returns the type it reads: {@code F} in its own {@code Of<F>}, or in that
   * of a shape it redefines.
   *
   * @return the form or Collar, or empty when it reads none
   */
  public Optional<Declaration.Type> form() {
    return reads().flatMap(Declaration.Use::type)
        .or(() -> supertypes().stream().map(Layout::form).flatMap(Optional::stream).findFirst());
  }

  /**
   * Returns the extensions its form reads, the one Tabbie writes first.
   *
   * @return the extensions, empty when its form names none
   */
  public List<String> extensions() {
    return form().flatMap(each -> each.annotation(Form.Extension.class))
        .map(each -> each.strings("value"))
        .orElse(List.of());
  }

  /**
   * Returns the extension its file has: its own strict one, a redefined
   * shape's, or its form's first.
   *
   * @return the extension without its dot, or empty when it has none
   */
  public Optional<String> extension() {
    return strict()
        .or(() -> redefines().stream().map(Layout::extension).flatMap(Optional::stream).findFirst())
        .or(() -> extensions().stream().findFirst());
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
    parts.add(type().display());
    parts.add(kind().map(each -> each.name().toLowerCase(Locale.ROOT)).orElse("-"));
    String where = located().shown();
    parts.add(kind().filter(each -> !each.folder()).flatMap(each -> extension())
        .filter(each -> !located().root())
        .map(extension -> String.format("%s.%s", where, extension))
        .orElse(where));
    parts.add(collaring().name().toLowerCase(Locale.ROOT));
    parts.add(installed() ? "installed" : tracked() ? "kept" : "scratch");
    List<String> applies = new ArrayList<>();
    declaration.since().ifPresent(version -> applies.add(String.format("since %s", version)));
    declaration.before().ifPresent(version -> applies.add(String.format("before %s", version)));
    declaration.environments().forEach(each -> applies.add(each.toLowerCase(Locale.ROOT)));
    if (!applies.isEmpty()) {
      parts.add(String.join(", ", applies));
    }
    return String.join(" | ", parts);
  }

  /**
   * Whether {@code @Shaped} is written on it, with a path or bare.
   *
   * @return true when it is
   */
  public boolean marked() {
    return type().has(Shaped.class);
  }

  /**
   * Returns its own path as written, empty when it keeps the path of the
   * shape it redefines.
   *
   * @return the path's parts, as written
   */
  public List<String> written() {
    return type().annotation(Shaped.class).map(each -> each.strings("value")).orElse(List.of());
  }

  /**
   * Returns the strict extension its own {@code @Shaped} asks for.
   *
   * @return the extension without its dot, or empty when it asks for none
   */
  public Optional<String> strict() {
    return type().annotation(Shaped.class).flatMap(each -> each.string("extension"));
  }

  /**
   * Whether it has a path: its own, or one it keeps from a shape it
   * redefines.
   *
   * @return true when it has
   */
  public boolean placed() {
    return !written().isEmpty() || supertypes().stream().anyMatch(Layout::placed);
  }

  /**
   * Returns the shapes it redefines: the ones it extends that have a path.
   *
   * @return their layouts, empty when it redefines none
   */
  public List<Layout> redefines() {
    return supertypes().stream().filter(Layout::placed).toList();
  }

  /**
   * Returns the type it is laid out inside: the one {@code @Shaped(in)} names,
   * or else the one it is written in.
   *
   * @return its layout, or empty for a top-level type
   */
  public Optional<Layout> enclosing() {
    Optional<Declaration.Type> in = type().annotation(Shaped.class)
        .flatMap(each -> each.types("in").stream().findFirst())
        .filter(each -> !each.isExactly(Shaped.class));
    return in.or(type()::enclosing).map(Layout::of);
  }

  /**
   * Returns the shape whose path its own continues: the shape it is laid out
   * inside. A registered type, a distribution among them, is a root.
   *
   * @return the shape's layout, or empty when its path starts at a root
   */
  public Optional<Layout> parent() {
    return enclosing().filter(each -> each.kind().isPresent() && !each.type().is(Distribution.class)
        && !each.type().has(Registered.class));
  }

  /**
   * Whether {@code @Collared} is written on it.
   *
   * @return true when it is
   */
  public boolean collared() {
    return type().has(Collared.class);
  }

  /**
   * Whether {@code @Collared} is written on it or on a shape it redefines.
   *
   * @return true when it is
   */
  public boolean collaredInLineage() {
    return collared() || supertypes().stream().anyMatch(Layout::collaredInLineage);
  }

  /**
   * Whether it reads {@code Of<@Collared F>}, written on it or on a shape it
   * redefines.
   *
   * @return true when it does
   */
  public boolean eachCollared() {
    return reads().map(use -> use.has(Collared.class))
        .orElseGet(() -> supertypes().stream().anyMatch(Layout::eachCollared));
  }

  /**
   * Whether it is a kind of Collar.
   *
   * @return true when it is
   */
  public boolean collar() {
    return type().is(Collar.class);
  }

  /**
   * Returns the collared shape it is laid out inside.
   *
   * @return the shape's layout, or empty when it is inside none
   */
  public Optional<Layout> collaredAround() {
    return outer(Layout::collared);
  }

  /**
   * Returns what it is laid out inside that is one per Collar already: a
   * Collar, or else a collared shape.
   *
   * @return its layout, or empty when it is inside none
   */
  public Optional<Layout> perCollarAround() {
    return collarAround().or(this::collaredAround);
  }

  /**
   * Whether it is a Collar's own part, or redefines one.
   *
   * @return true when it is
   */
  public boolean partOfCollar() {
    return collarAround().isPresent() || redefines().stream().anyMatch(Layout::partOfCollar);
  }

  /**
   * Whether it is one per Collar through what it extends: a Collar's part, or
   * a collared shape.
   *
   * @return true when it is
   */
  public boolean oneEach() {
    return supertypes().stream().anyMatch(each -> each.partOfCollar() || each.collaredInLineage() || each.oneEach());
  }

  /**
   * Decides whether it is kept when it says nothing itself: the nearest type
   * it extends that says, else the nearest type it is laid out inside that
   * says, else kept only as part of each Collar.
   *
   * @return whether it is kept, and what decided it
   */
  public Kept around() {
    Deque<Layout> pending = new ArrayDeque<>(supertypes());
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Layout next = pending.removeFirst();
      if (!seen.add(next.type().qualified())) {
        continue;
      }
      if (next.type().has(Tracked.class)) {
        return new Kept(true, String.format("it extends %s, which is tracked", next.type().display()));
      }
      if (next.type().has(Untracked.class)) {
        return new Kept(false, String.format("it extends %s, which is untracked", next.type().display()));
      }
      pending.addAll(next.supertypes());
    }
    Optional<Layout> outer = enclosing();
    while (outer.isPresent()) {
      Layout each = outer.get();
      String display = each.type().display();
      if (each.collar()) {
        return new Kept(true, String.format("it's inside %s, which is a Collar", display));
      }
      if (each.collared()) {
        return new Kept(true, String.format("it's inside %s, which is collared", display));
      }
      if (each.type().has(Tracked.class)) {
        return new Kept(true, String.format("it's inside %s, which is tracked", display));
      }
      if (each.type().has(Untracked.class)) {
        return new Kept(false, String.format("it's inside %s, which is untracked", display));
      }
      outer = each.enclosing();
    }
    if (collared() || oneEach() || eachCollared()) {
      return new Kept(true, "it's part of each Collar");
    }
    return new Kept(false, "nothing around it is kept");
  }

  /**
   * Returns its own path, each part saying what its {@code %s} stands for.
   * With {@code @Collared}, every {@code %s} but a list's last is the
   * Collar's name. Otherwise only the last part takes one: each element's in
   * a list (its Collar's, for {@code Of<@Collared F>}), and the one node there
   * in a File or Folder.
   *
   * @return its own path, empty when it keeps a redefined shape's
   */
  public Path path() {
    List<String> written = written();
    int last = written.size() - 1;
    boolean collared = collaredInLineage();
    List<Segment> segments = new ArrayList<>();
    for (int index = 0; index < written.size(); index++) {
      String part = written.get(index);
      Optional<Stands> stands = Optional.empty();
      if (part.contains("%s")) {
        if (collared) {
          stands = Optional.of(!many() || index < last ? Stands.COLLAR : Stands.EACH);
        } else if (index == last) {
          stands = Optional.of(!many() ? Stands.ONE : eachCollared() ? Stands.COLLAR : Stands.EACH);
        }
      }
      segments.add(new Segment(part, stands));
    }
    return new Path(segments);
  }

  /**
   * Finds the nearest type it is laid out inside that passes a test.
   *
   * @param test the test
   * @return its layout, or empty when none passes
   */
  private Optional<Layout> outer(Predicate<Layout> test) {
    Optional<Layout> outer = enclosing();
    while (outer.isPresent()) {
      if (test.test(outer.get())) {
        return outer;
      }
      outer = outer.get().enclosing();
    }
    return Optional.empty();
  }

  /**
   * Reads a type's layout.
   *
   * @param type the type, as a reader sees it
   * @return its layout
   */
  public static Layout of(@NonNull Declaration.Type type) {
    return new Layout(new Declaration(type));
  }

  /**
   * Returns the type it lays out.
   *
   * @return the type, as a reader sees it
   */
  public Declaration.Type type() {
    return declaration.type();
  }

  /**
   * Returns the layouts of the types it extends directly.
   *
   * @return their layouts
   */
  public List<Layout> supertypes() {
    return declaration.supertypes().stream().map(Layout::new).toList();
  }
}
