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
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Coat;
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
 * ({@link Tracked @Tracked}), or that it is one per layer of a Coat kind, by
 * naming the layer in its path. Anything no shape mentions is scratch.
 *
 * <p>
 * A shape's path continues the path of the shape it is nested in. A shape
 * nested directly in a registered type, or in a plain interface grouping
 * declarations, starts at its root: a Cat's folder for a distribution or a
 * family, or a layer's folder for a {@link Coat} kind.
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
@Ruled({Shaped.RedefinitionSaysShaped.class, Shaped.BareOnlyOnRedefinition.class, Shaped.DefinitionHasPath.class,
    Shaped.RedefinitionChangesSomething.class, Shaped.PathNamesEachFolder.class, Shaped.PathStaysInside.class,
    Shaped.PlaceholdersKnown.class, Shaped.MovedPartNamesLayer.class, Shaped.ReadsFormOrCoat.class,
    Shaped.CoatReadByFolder.class, Shaped.LayerNotNested.class, Shaped.ListPerLayerNamesLayerAndEach.class,
    Shaped.OnePlaceholderAtMost.class, Shaped.PlaceholderInLastPart.class, Shaped.ManyNamesEach.class,
    Shaped.NameLeavesOutExtension.class, Shaped.ExtensionReadByForm.class})
public @interface Shaped {

  /**
   * Returns the path from where the shape is declared, one plain name per
   * part, never {@code .}, {@code ..} or {@code ...}. With a form, the last
   * part leaves out the extension, which the form adds. Two kinds of
   * placeholder stand for names the path can't know:
   * <ul>
   * <li>{@value Shaped#NAME}, in the last part, is the node's own name: in a
   * File or Folder, whatever the one node there is called; in Files or
   * Folders, each one's, by which it is told apart; in an {@code @Install}
   * shape, the add-on's or build's file name;</li>
   * <li>a Coat kind's, its simple name with a lower-case first letter in
   * braces, such as {@code {world}}, makes the shape one per layer of that
   * kind, and is the layer's name. It names a kind whose layers the shape's
   * owner holds: one its shapes read, such as
   * {@code Shaped.Folders.Of<World>}, whose folders are each a layer, named
   * by {@value Shaped#NAME}.</li>
   * </ul>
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
   * The placeholder for a node's own name.
   */
  String NAME = "{name}";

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
     * @param <Interpreted> the form it is read in, or the Coat kind whose
     *                      layer it is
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
   * Every file its {@value Shaped#NAME} matches, by the name it stands for.
   */
  @Ruled(Shaped.class)
  interface Files {

    /**
     * Returns every file there, by the name its {@value Shaped#NAME} stands
     * for. The runner implements it.
     *
     * @return the files, empty when none is there
     */
    @NonNull
    Map<String, ? extends File> files();

    /**
     * Returns the file with a name, there or not yet. The runner implements
     * it.
     *
     * @param name what {@value Shaped#NAME} stands for
     * @return the file
     */
    @NonNull
    File file(@NonNull String name);

    /**
     * Every file its {@value Shaped#NAME} matches, each read in a form.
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
   * Every folder its {@value Shaped#NAME} matches, by the name it stands for.
   */
  @Ruled(Shaped.class)
  interface Folders {

    /**
     * Returns every folder there, by the name its {@value Shaped#NAME}
     * stands for. The runner implements it.
     *
     * @return the folders, empty when none is there
     */
    @NonNull
    Map<String, ? extends Folder> folders();

    /**
     * Returns the folder with a name, there or not yet. The runner implements
     * it.
     *
     * @param name what {@value Shaped#NAME} stands for
     * @return the folder
     */
    @NonNull
    Folder folder(@NonNull String name);

    /**
     * Every folder its {@value Shaped#NAME} matches, each read in a form, or
     * each a layer of a Coat kind.
     *
     * @param <Interpreted> the form each is read in, or the Coat kind each is a
     *                      layer of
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
  record RedefinitionSaysShaped(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().stream()
          .findFirst()
          .filter(redefined -> !type.has(Shaped.class))
          .map(redefined -> Reason.Declaration.of(RedefinitionSaysShaped.class, type.display(), "%s redefines %s.",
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
  record BareOnlyOnRedefinition(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().isEmpty() && type.has(Shaped.class) && layout.written().isEmpty()
          && layout.kind().isPresent()
              ? Optional.of(Reason.Declaration.of(BareOnlyOnRedefinition.class, type.display(),
                  "%s has @Shaped without a path, which marks a redefinition, but it redefines no shape.")
                  .withFix(new Fix.Help("Give it a path.")))
              : Optional.empty();
    }
  }

  /**
   * A shape that redefines none writes its own path, so its name never
   * follows the type's.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(BareOnlyOnRedefinition.class)
  record DefinitionHasPath(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.kind()
          .filter(kind -> layout.redefines().isEmpty() && layout.written().isEmpty()
              && !Layout.Kind.declares(type.qualified()))
          .map(kind -> Reason.Declaration.of(DefinitionHasPath.class, type.display(),
              "%s is a %s shape that redefines none, so it needs a path of its own.", kind.noun())
              .withFix(new Fix.Add("@Shaped", "with its path")));
    }
  }

  /**
   * A redefinition changes something about the shape it redefines.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record RedefinitionChangesSomething(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.redefines().stream()
          .findFirst()
          .filter(redefined -> type.has(Shaped.class) && layout.written().isEmpty()
              && type.annotations().size() == 1 && type.empty())
          .map(redefined -> Reason.Declaration.of(RedefinitionChangesSomething.class, type.display(),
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
  record PathNamesEachFolder(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return odd(layout.written())
          .filter("..."::equals)
          .map(odd -> Reason.Declaration.of(PathNamesEachFolder.class, type.display(),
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
  record PathStaysInside(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return PathNamesEachFolder.odd(layout.written())
          .filter(odd -> !odd.equals("..."))
          .map(odd -> Reason.Declaration.of(PathStaysInside.class, type.display(), "%s's path \"%s\" has \"%s\".",
              String.join("/", layout.written()), odd)
              .withFix(new Fix.Help("A path stays inside where it's declared, so each part must be a plain name.")));
    }
  }

  /**
   * A path's only placeholders are {@value Shaped#NAME} and those of the Coat
   * kinds whose layers the shape's owner holds, such as {@code {world}}.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({PathNamesEachFolder.class, PathStaysInside.class})
  record PlaceholdersKnown(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    /**
     * What looks like a placeholder: a format such as {@code %s}, or a word
     * in braces, or a lone brace.
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("%.?|\\{[^}/]*}?|}");

    @Override
    public Optional<Reason.Declaration> refusal() {
      String joined = String.join("/", layout.written());
      List<String> known = Layout.worn(type).stream().map(Layout::placeholder).toList();
      Matcher found = PLACEHOLDER.matcher(joined);
      while (found.find()) {
        String each = found.group();
        if (!each.equals(NAME) && !known.contains(each)) {
          return Optional.of(Reason.Declaration.of(PlaceholdersKnown.class, type.display(),
              "%s's path \"%s\" has %s, which isn't a placeholder.", joined, each)
              .withFix(new Fix.Help(known.isEmpty()
                  ? "Write {name} for the node's own name."
                  : String.format("Write {name} for the node's own name, or %s for each layer's.",
                      String.join(" or ", known)))));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A layer's part given a path of its own names the layer with its Coat
   * kind's placeholder, so it is still one per layer.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(PlaceholdersKnown.class)
  record MovedPartNamesLayer(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean named = layout.layering() == Layout.Layering.NODE || layout.layering() == Layout.Layering.LIST;
      return layout.redefines().stream()
          .findFirst()
          .filter(moved -> !layout.written().isEmpty() && !named && layout.oneEach())
          .map(moved -> Reason.Declaration.of(MovedPartNamesLayer.class, type.display(),
              "%1$s gives %2$s a path of its own, and %2$s is part of each layer.", moved.type().display())
              .withFix(new Fix.Help(moved.layer()
                  .map(kind -> String.format("Name the layer in its path with %s.", Layout.placeholder(kind)))
                  .orElse("Name the layer in its path with its Coat kind's placeholder."))));
    }
  }

  /**
   * What a shape reads is a form or a Coat kind.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record ReadsFormOrCoat(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.reads()
          .flatMap(Declaration.Use::type)
          .filter(read -> !read.is(Form.class) && !read.is(Coat.class))
          .map(read -> Reason.Declaration.of(ReadsFormOrCoat.class, type.display(),
              "%s reads %s, which is neither a form nor a Coat kind.", read.display())
              .withFix(new Fix.Help("Read a type extending Form, or one extending Coat.")));
    }
  }

  /**
   * Only a folder reads a Coat kind, since each layer is a folder.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(ReadsFormOrCoat.class)
  record CoatReadByFolder(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return layout.reads()
          .flatMap(Declaration.Use::type)
          .filter(read -> read.is(Coat.class) && layout.kind().filter(kind -> !kind.folder()).isPresent())
          .map(read -> Reason.Declaration.of(CoatReadByFolder.class, type.display(),
              "%s reads %s, a Coat kind, but it's a file, and each layer is a folder.", read.name())
              .withFix(new Fix.Help(String.format("Extend Shaped.Folder.Of<%1$s>, or Shaped.Folders.Of<%1$s>.",
                  read.name()))));
    }
  }

  /**
   * A shape makes itself one per layer of a Coat kind only outside that
   * kind's layers: inside the kind, or a shape one per its layers, it is part
   * of each already.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After({MovedPartNamesLayer.class, CoatReadByFolder.class})
  record LayerNotNested(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean named = (layout.layering() == Layout.Layering.NODE || layout.layering() == Layout.Layering.LIST)
          && !layout.written().isEmpty();
      boolean each = layout.eachLayer() && layout.many();
      Optional<Declaration.Type> kind = named || each ? layout.layer() : Optional.empty();
      return layout.within()
          .filter(around -> kind.isPresent() && kind(around).filter(same -> same.is(kind.get())).isPresent())
          .map(around -> Reason.Declaration.of(LayerNotNested.class, type.display(),
              "%s is inside %s, which is %s, so it's already part of each %s.", around.type().display(),
              around.type().is(Coat.class) && around.kind().isEmpty() ? "a Coat kind" : "one per layer",
              kind.get().name())
              .withFix(named
                  ? new Fix.Help(String.format("Remove %s from its path.", Layout.placeholder(kind.get())))
                  : new Fix.Help(String.format("Declare it outside %s.", around.type().display()))));
    }

    /**
     * Returns the Coat kind a layout is one per layer of: the kind itself, or
     * the one a shape is one per layer of.
     *
     * @param around the layout
     * @return the Coat kind, or empty when it is none
     */
    private static Optional<Declaration.Type> kind(Layout around) {
      return around.type().is(Coat.class) && around.kind().isEmpty()
          ? Optional.of(around.type())
          : around.layer();
    }
  }

  /**
   * A list one per layer names the layer in a folder before its path's last
   * part, and each element with {@value Shaped#NAME} in the last.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(LayerNotNested.class)
  record ListPerLayerNamesLayerAndEach(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> written = layout.written();
      List<Layout.Segment> segments = layout.path().segments();
      Optional<String> layer = segments.stream().map(Layout.Segment::layer).flatMap(Optional::stream).findFirst();
      if (written.isEmpty() || layer.isEmpty() || !layout.many()) {
        return Optional.empty();
      }
      boolean named = written.getLast().contains(NAME)
          && segments.subList(0, segments.size() - 1).stream().anyMatch(each -> each.layer().isPresent());
      String placeholder = String.format("{%s}", layer.get());
      String base = written.getFirst().replace(NAME, "").replace(placeholder, "").replaceAll("^_+|_+$", "");
      String example = String.format("\"%s_%s\", \"%s\"", placeholder, base.isEmpty() ? "list" : base, NAME);
      return named
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(ListPerLayerNamesLayerAndEach.class, type.display(), """
              %s is one list per layer, so its path names the layer with %s in a folder before the last part, and \
              each %s with {name} in the last, such as {%s}.""", placeholder, layout.kind().orElseThrow().noun(),
              example));
    }
  }

  /**
   * A path holds each placeholder once at most, and each part one at most.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(MovedPartNamesLayer.class)
  record OnePlaceholderAtMost(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    /**
     * A placeholder: a word in braces.
     */
    private static final Pattern WORD = Pattern.compile("\\{[^}/]+}");

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Layout.Segment> segments = layout.path().segments();
      List<String> found = WORD.matcher(String.join("/", layout.written())).results()
          .map(MatchResult::group)
          .toList();
      boolean twice = found.stream().distinct().count() < found.size()
          || segments.stream().anyMatch(each -> each.placeholders() > 1);
      return twice
          ? Optional.of(Reason.Declaration.of(OnePlaceholderAtMost.class, type.display(),
              "%s's path \"%s\" has more than one placeholder where one goes.", String.join("/", layout.written()))
              .withFix(new Fix.Help("Name each part with one placeholder at most, and each once.")))
          : Optional.empty();
    }
  }

  /**
   * Only a path's last part takes {@value Shaped#NAME}.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(MovedPartNamesLayer.class)
  record PlaceholderInLastPart(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> written = layout.written();
      return written.size() > 1 && written.subList(0, written.size() - 1).stream().anyMatch(part -> part.contains(NAME))
          ? Optional.of(Reason.Declaration.of(PlaceholderInLastPart.class, type.display(),
              "%s has {name} before the last part of \"%s\".", String.join("/", written))
              .withFix(new Fix.Help(
                  "Only the last part takes {name}, so declare that folder as a shape and nest this one in it.")))
          : Optional.empty();
    }
  }

  /**
   * A shape holding many names each in its path's last part, to tell them
   * apart, with {@value Shaped#NAME}: each layer's name, where each is a
   * layer.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(MovedPartNamesLayer.class)
  record ManyNamesEach(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean perLayer = layout.path().segments().stream().anyMatch(each -> each.layer().isPresent());
      if (layout.written().isEmpty() || perLayer || !layout.many()) {
        return Optional.empty();
      }
      String placeholder = NAME;
      return layout.written().getLast().contains(placeholder)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(ManyNamesEach.class, type.display(),
              "%s extends %s, so its path needs %s in the last part, such as \"%s/%s\".",
              layout.kind().orElseThrow().shown(), placeholder, String.join("/", layout.written()), placeholder));
    }
  }

  /**
   * A file is named without the extension its form adds.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(MovedPartNamesLayer.class)
  record NameLeavesOutExtension(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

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
            return Reason.Declaration.of(NameLeavesOutExtension.class, type.display(),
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
  @Rule.After(MovedPartNamesLayer.class)
  record ExtensionReadByForm(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<String> extensions = layout.extensions();
      if (layout.written().isEmpty() || layout.form().isEmpty() || extensions.isEmpty()) {
        return Optional.empty();
      }
      return type.annotation(Shaped.class)
          .flatMap(each -> each.string("extension"))
          .filter(strict -> !extensions.contains(strict))
          .map(strict -> Reason.Declaration.of(ExtensionReadByForm.class, type.display(),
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

}
