package cat.tabbie.sdk.shape;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.tree.Node;
import cat.tabbie.sdk.tree.Source;
import lombok.NonNull;

/**
 * Declares a shape: a file or folder a type says something about, as a nested
 * interface extending one of the four kinds here. A shape is declared only to
 * say something about its place: that the lock's files go there
 * ({@link cat.tabbie.sdk.moment.Install @Install}), that it is kept
 * ({@link Tracked @Tracked}), or that it is one per Collar
 * ({@link Collared @Collared}). Anything no shape mentions is scratch.
 *
 * <p>
 * A shape's path continues the path of the shape it is nested in. A shape
 * nested directly in a registered type, or in a plain interface grouping
 * declarations, starts at its root: a Cat's folder for a distribution or a
 * family, or a save's folder for a {@link cat.tabbie.sdk.metatabbie.Collar}.
 * A shape extending another redefines it, by identity: where it is, how it is
 * kept, when it applies. Every redefinition says so with {@code @Shaped}: with
 * a path where it moves, and bare where it stays.
 *
 * <p>
 * The SDK's {@link cat.tabbie.sdk.registry.Rule rules} check every shape, when
 * a module compiles and again when the registry loads it, with the same
 * messages.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Shaped.Unmarked.class, Shaped.Stray.class, Shaped.Same.class, Shaped.Deep.class, Shaped.Escape.class,
    Shaped.WildFormat.class, Shaped.Unsaid.class, Shaped.Unread.class, Shaped.Enclosed.class, Shaped.Herd.class,
    Shaped.Nameless.class, Shaped.WildMany.class, Shaped.WildEarly.class, Shaped.Tame.class, Shaped.Doubled.class,
    Shaped.Foreign.class, Shaped.Single.class, Shaped.Uncollared.class})
public @interface Shaped {

  /**
   * Returns the path from where the shape is declared, one plain name per
   * part, never {@code .}, {@code ..} or {@code ...}. With a form, the last
   * part leaves out the extension, which the form adds. A {@code %s} in the
   * last part stands for any text: in a File or Folder, the one node it
   * matches; in Files or Folders, each one, by what {@code %s} stands for. In
   * an {@code @Install} shape it is the add-on's or build's file name. With
   * {@link Collared @Collared}, the other {@code %s} is the Collar's name.
   *
   * @return the path, or empty on a redefinition keeping the path of the
   *         shape it redefines
   */
  String[] value() default {};

  /**
   * Returns the one extension the shape's file has, which its form must
   * read.
   *
   * @return the strict extension, or empty for the form's first
   */
  String extension() default "";

  /**
   * Returns the type the shape is laid out as if declared inside, for
   * another module's type: a family's folder inside each save, written
   * {@code in = World.class}.
   *
   * @return the type, or {@code Shaped.class} for where it is declared
   */
  Class<?> in() default Shaped.class;

  /**
   * One file.
   */
  @Ruled(Shaped.class)
  interface File {

    /**
     * Returns the file's node in the Cat. The runner implements it.
     *
     * @return the file's node
     */
    @NonNull
    Node.File node();

    /**
     * Writes the file's new content, such as a form's
     * {@code with(...)} gives. The runner keeps the write in the plan it
     * works out, so the plan shows it, a later read sees it, and nothing
     * reaches the Cat before the plan applies.
     *
     * @param content the file's new content
     * @throws IOException when the write is refused
     */
    void write(@NonNull Source.File content) throws IOException;

    /**
     * One file read in a form.
     *
     * @param <Interpreted> the form it is read in
     */
    interface Of<Interpreted> extends File {

      /**
       * Returns the file read in its form. The runner implements it.
       *
       * @return the form
       */
      @NonNull
      Interpreted form();
    }
  }

  /**
   * One folder.
   */
  @Ruled(Shaped.class)
  interface Folder {

    /**
     * Returns the folder's node in the Cat. The runner implements it.
     *
     * @return the folder's node
     */
    @NonNull
    Node.Directory node();

    /**
     * Returns a shape nested in this folder, as this folder has it. The
     * runner implements it.
     *
     * @param <Declared> the nested shape's type
     * @param shape      the nested shape's type
     * @return the shape
     */
    @NonNull
    <Declared> Declared at(@NonNull Class<Declared> shape);

    /**
     * One folder read in a form.
     *
     * @param <Interpreted> the form it is read in, or the Collar each folder
     *                      is
     */
    interface Of<Interpreted> extends Folder {

      /**
       * Returns the folder read in its form. The runner implements it.
       *
       * @return the form
       */
      @NonNull
      Interpreted form();
    }
  }

  /**
   * Every file its {@code %s} matches, by the name {@code %s} stands for.
   */
  @Ruled(Shaped.class)
  interface Files {

    /**
     * Returns every file there, by the name its {@code %s} stands for. The
     * runner implements it.
     *
     * @return the files, empty when none is there
     */
    @NonNull
    Map<String, ? extends File> files();

    /**
     * Returns the file with a name, there or not yet. The runner implements
     * it.
     *
     * @param name what {@code %s} stands for
     * @return the file
     */
    @NonNull
    File file(@NonNull String name);

    /**
     * Every file its {@code %s} matches, each read in a form.
     *
     * @param <Interpreted> the form each is read in
     */
    interface Of<Interpreted> extends Files {

      @Override
      @NonNull
      Map<String, File.Of<Interpreted>> files();

      @Override
      @NonNull
      File.Of<Interpreted> file(@NonNull String name);
    }
  }

  /**
   * Every folder its {@code %s} matches, by the name {@code %s} stands for.
   */
  @Ruled(Shaped.class)
  interface Folders {

    /**
     * Returns every folder there, by the name its {@code %s} stands for. The
     * runner implements it.
     *
     * @return the folders, empty when none is there
     */
    @NonNull
    Map<String, ? extends Folder> folders();

    /**
     * Returns the folder with a name, there or not yet. The runner implements
     * it.
     *
     * @param name what {@code %s} stands for
     * @return the folder
     */
    @NonNull
    Folder folder(@NonNull String name);

    /**
     * Every folder its {@code %s} matches, each read in a form, or each a
     * Collar.
     *
     * @param <Interpreted> the form each is read in, or the Collar each is
     */
    interface Of<Interpreted> extends Folders {

      @Override
      @NonNull
      Map<String, Folder.Of<Interpreted>> folders();

      @Override
      @NonNull
      Folder.Of<Interpreted> folder(@NonNull String name);
    }
  }

  /**
   * A redefinition says so: a shape extending another that has a path
   * carries {@code @Shaped}, bare where it stays, with a path where it moves.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Unmarked(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().stream()
          .findFirst()
          .filter(redefined -> !type.has(Shaped.class))
          .map(redefined -> Reason.Declaration.of(Unmarked.class, type.display(), "%s redefines %s.",
              redefined.type().display())
              .withFix(new Fix.Add("@Shaped",
                  "so readers can see it: bare where it stays, with a path where it moves")));
    }
  }

  /**
   * A bare {@code @Shaped}, which marks a redefinition, sits only on a shape
   * that redefines one.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Stray(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().isEmpty() && type.has(Shaped.class) && layout.written().isEmpty()
          && layout.kind().isPresent()
              ? Optional.of(Reason.Declaration.of(Stray.class, type.display(),
                  "%s has @Shaped without a path, which marks a redefinition, but it redefines no shape.")
                  .withFix(new Fix.Help("Give it a path.")))
              : Optional.empty();
    }
  }

  /**
   * A redefinition changes something about the shape it redefines.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Same(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().stream()
          .findFirst()
          .filter(redefined -> type.has(Shaped.class) && layout.written().isEmpty()
              && type.annotations().size() == 1 && type.empty())
          .map(redefined -> Reason.Declaration.of(Same.class, type.display(),
              "%s redefines %s but changes nothing about it, so it says nothing.", redefined.type().display())
              .withFix(new Fix.Help("Give it a path, tracking or an install, or remove it.")));
    }
  }

  /**
   * A path names each folder in between, since 1.0 has no {@code ...}.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Deep(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return odd(layout.written())
          .filter("..."::equals)
          .map(odd -> Reason.Declaration.of(Deep.class, type.display(),
              "%s's path \"%s\" has \"...\" for folders in between, which 1.0 doesn't support.",
              String.join("/", layout.written()))
              .withFix(new Fix.Help("Declare each folder as a shape and nest them.")));
    }

    /**
     * Finds a path's first part that is not one plain name: empty,
     * {@code .}, {@code ..}, {@code ...}, or holding a separator.
     *
     * @param written the path's parts, as written
     * @return the part, or empty when every part is a plain name
     */
    static Optional<String> odd(List<String> written) {
      return written.stream()
          .filter(part -> part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("...")
              || part.contains("/") || part.contains("\\"))
          .findFirst();
    }
  }

  /**
   * A path stays inside where it's declared: each part one plain name.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Escape(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return Deep.odd(layout.written())
          .filter(odd -> !odd.equals("..."))
          .map(odd -> Reason.Declaration.of(Escape.class, type.display(), "%s's path \"%s\" has \"%s\".",
              String.join("/", layout.written()), odd)
              .withFix(new Fix.Help("A path stays inside where it's declared, so each part must be a plain name.")));
    }
  }

  /**
   * A path has no {@code %} format but {@code %s}.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class})
  record WildFormat(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      String joined = String.join("/", layout.written());
      return joined.replace("%s", "").contains("%")
          ? Optional.of(Reason.Declaration.of(WildFormat.class, type.display(),
              "%s's path \"%s\" has a %% format other than %%s.", joined)
              .withFix(new Fix.Help("Only %s is allowed.")))
          : Optional.empty();
    }
  }

  /**
   * A Collar's part given a path of its own says {@code @Collared}, so its
   * {@code %s} reads as the Collar's name.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class})
  record Unsaid(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().stream()
          .findFirst()
          .filter(moved -> !layout.written().isEmpty() && !type.has(Collared.class) && layout.oneEach())
          .map(moved -> Reason.Declaration.of(Unsaid.class, type.display(),
              "%1$s gives %2$s a path of its own, and %2$s is part of each Collar.", moved.type().display())
              .withFix(new Fix.Help("Add @Collared, so %s reads as the Collar's name.")));
    }
  }

  /**
   * What a shape reads is a form or a Collar.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record Unread(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.reads()
          .flatMap(Declaration.Use::type)
          .filter(read -> !read.is(Form.class) && !read.is(Collar.class))
          .map(read -> Reason.Declaration.of(Unread.class, type.display(),
              "%s reads %s, which is neither a form nor a Collar.", read.display())
              .withFix(new Fix.Help("Read a type extending Form, or one extending Collar.")));
    }
  }

  /**
   * {@code @Collared} sits outside anything one per Collar already: a Collar,
   * or a collared shape.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class, Unread.class})
  record Enclosed(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean collared = type.has(Collared.class) && !layout.written().isEmpty()
          || layout.eachCollared() && layout.many();
      return layout.within()
          .filter(around -> collared)
          .map(around -> Reason.Declaration.of(Enclosed.class, type.display(),
              "%s is inside %s, which is %s, so it's already part of each Collar.", around.type().display(),
              around.type().is(Collar.class) ? "a Collar" : "collared")
              .withFix(new Fix.Remove("@Collared")));
    }
  }

  /**
   * A collared list's path has two {@code %s}: the Collar's name in a folder
   * before the last part, and each element's in the last.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class, Enclosed.class})
  record Herd(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> written = layout.written();
      if (written.isEmpty() || !type.has(Collared.class) || !layout.many()) {
        return Optional.empty();
      }
      List<Layout.Segment> segments = layout.path().segments();
      long collars = segments.stream()
          .filter(each -> each.stands().filter(Layout.Stands.COLLAR::equals).isPresent())
          .count();
      long wildcards = segments.stream().mapToLong(Layout.Segment::wildcards).sum();
      Layout.Segment last = segments.getLast();
      if (collars == 1 && last.wildcards() == 1 && wildcards == 2) {
        return Optional.empty();
      }
      List<String> example = written.size() > 1 ? written : List.of(last.text(), "%s");
      return Optional.of(Reason.Declaration.of(Herd.class, type.display(), """
          %s has @Collared on a list, so its path needs two %%s: the Collar's name in a folder before the last \
          part, and each %s's in the last, such as {%s}.""", layout.kind().orElseThrow().noun(),
          String.join(", ", example.stream().map(each -> String.format("\"%s\"", each)).toList())));
    }
  }

  /**
   * A collared node names itself with one {@code %s}, for the Collar's name.
   *
   * @param type    the declared type
   * @param layout  its layout
   * @param keeping what it keeps
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class, Enclosed.class})
  record Nameless(@NonNull Declaration.Type type, @NonNull Layout layout, @NonNull Metatabbie.Keeping keeping)
      implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (!type.has(Collared.class)) {
        return Optional.empty();
      }
      Optional<String> example;
      if (layout.written().isEmpty()) {
        example = keeping.metatabbie() ? Optional.empty() : Optional.of("%s");
      } else {
        List<Layout.Segment> segments = layout.path().segments();
        long wildcards = segments.stream().mapToLong(Layout.Segment::wildcards).sum();
        example = !layout.many() && wildcards != 1
            ? Optional.of(String.format("%%s_%s", segments.getLast().text()))
            : Optional.empty();
      }
      return example.map(each -> Reason.Declaration.of(Nameless.class, type.display(),
          "%s has @Collared, so it needs its own @Shaped with one %%s for the Collar's name, such as \"%s\".",
          each));
    }
  }

  /**
   * A path holds one {@code %s} at most.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class})
  record WildMany(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      long wildcards = layout.path().segments().stream().mapToLong(Layout.Segment::wildcards).sum();
      return !type.has(Collared.class) && wildcards > 1
          ? Optional.of(Reason.Declaration.of(WildMany.class, type.display(),
              "%s's path \"%s\" has more than one %%s.", String.join("/", layout.written()))
              .withFix(new Fix.Help("A shape takes one.")))
          : Optional.empty();
    }
  }

  /**
   * Only a path's last part takes {@code %s}.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class})
  record WildEarly(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Layout.Segment> segments = layout.path().segments();
      long wildcards = segments.stream().mapToLong(Layout.Segment::wildcards).sum();
      return !type.has(Collared.class) && wildcards == 1 && segments.getLast().wildcards() == 0
          ? Optional.of(Reason.Declaration.of(WildEarly.class, type.display(),
              "%s has %%s before the last part of \"%s\".", String.join("/", layout.written()))
              .withFix(new Fix.Help(
                  "Only the last part takes %s, so declare that folder as a shape and nest this one in it.")))
          : Optional.empty();
    }
  }

  /**
   * A shape holding many has a {@code %s} in its path's last part, to tell
   * them apart.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class})
  record Tame(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      long wildcards = layout.path().segments().stream().mapToLong(Layout.Segment::wildcards).sum();
      return !layout.written().isEmpty() && !type.has(Collared.class) && layout.many() && wildcards == 0
          ? Optional.of(Reason.Declaration.of(Tame.class, type.display(),
              "%s extends %s, so its path needs %%s in the last part, such as \"%s/%%s\".",
              layout.kind().orElseThrow().shown(), String.join("/", layout.written())))
          : Optional.empty();
    }
  }

  /**
   * A file is named without the extension its form adds.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class})
  record Doubled(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> extensions = layout.extensions();
      if (layout.written().isEmpty() || layout.form().isEmpty() || extensions.isEmpty()) {
        return Optional.empty();
      }
      String last = layout.written().getLast();
      return extensions.stream()
          .filter(extension -> last.endsWith(String.format(".%s", extension)))
          .findFirst()
          .map(extension -> {
            String stem = last.substring(0, last.length() - extension.length() - 1);
            String fix = extension.equals(extensions.getFirst())
                ? String.format("@Shaped(\"%s\")", stem)
                : String.format("@Shaped(value = \"%s\", extension = \"%s\")", stem, extension);
            return Reason.Declaration.of(Doubled.class, type.display(),
                "%s names its file %s, but %s adds the extension itself.", last, layout.form().get().name())
                .withFix(new Fix.Write(fix));
          });
    }
  }

  /**
   * A strict extension is one the shape's form reads.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({Deep.class, Escape.class, WildFormat.class, Unsaid.class})
  record Foreign(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> extensions = layout.extensions();
      if (layout.written().isEmpty() || layout.form().isEmpty() || extensions.isEmpty()) {
        return Optional.empty();
      }
      return type.annotation(Shaped.class)
          .flatMap(each -> each.string("extension"))
          .filter(strict -> !extensions.contains(strict))
          .map(strict -> Reason.Declaration.of(Foreign.class, type.display(),
              "%1$s asks for .%2$s, but its form, %3$s, reads %4$s.", strict, layout.form().get().name(),
              listed(extensions))
              .withFix(new Fix.Help(String.format("Use one of those, or a form that reads .%s.", strict))));
    }

    /**
     * Lists extensions as a message names them, each with its dot.
     *
     * @param extensions the extensions, in order
     * @return such as {@code .zip}, or {@code .zip, .jar and .mcpack}
     */
    private static String listed(List<String> extensions) {
      List<String> dotted = extensions.stream().map(each -> String.format(".%s", each)).toList();
      return dotted.size() == 1
          ? dotted.getFirst()
          : String.format("%s and %s", String.join(", ", dotted.subList(0, dotted.size() - 1)), dotted.getLast());
    }
  }

  /**
   * {@code Of<@Collared F>} sits on a list; a single file or folder carries
   * {@code @Collared} itself.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(Unread.class)
  record Single(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.kind()
          .filter(kind -> layout.eachCollared() && !layout.many())
          .map(kind -> Reason.Declaration.of(Single.class, type.display(),
              "%s puts @Collared on the type it reads, but it's one %s.", kind.noun())
              .withFix(new Fix.Help("Put @Collared on the shape itself, with %s in its path for the Collar's name.")));
    }
  }

  /**
   * A folder read as a Collar says how it is one per Collar.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(Unread.class)
  record Uncollared(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (layout.eachCollared()) {
        return Optional.empty();
      }
      return layout.form()
          .filter(form -> form.is(Collar.class) && layout.reads().isPresent() && !type.has(Collared.class)
              && layout.within().isEmpty())
          .map(form -> layout.many()
              ? Reason.Declaration.of(Uncollared.class, type.display(),
                  "%1$s holds folders read as %2$s, a Collar, so each one is a Collar.", form.name())
                  .withFix(new Fix.Write(String.format("Shaped.Folders.Of<@Collared %s>", form.name())))
              : Reason.Declaration.of(Uncollared.class, type.display(),
                  "%s is a folder read as %s, a Collar, so it's a Collar's.", form.name())
                  .withFix(new Fix.Help("Add @Collared, with %s in its path for the Collar's name.")));
    }
  }

}
