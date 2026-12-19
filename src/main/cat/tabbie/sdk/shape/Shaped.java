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

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.tree.Node;
import cat.tabbie.sdk.tree.Source;
import lombok.NonNull;

/**
 * Declares a shape: a file or folder a type says something about, as a nested
 * interface extending one of the four kinds here. A shape is declared only to
 * say something about its place: that the lock's files go there
 * ({@link cat.tabbie.sdk.moment.Install @Install}), that it is kept
 * ({@link Tracked @Tracked}), or that it is one per patch, by naming the
 * patch in its path. Anything no shape mentions is scratch.
 *
 * <p>
 * A shape's path continues the path of the shape it is nested in. A shape
 * nested directly in a registered type, or in a plain interface grouping
 * declarations, starts at its root: a Cat's folder for a distribution or a
 * family, or each one's folder for a {@link Patch patch}.
 * A shape extending another redefines it, by identity: where it is, how it is
 * kept, when it applies. Every redefinition says so with {@code @Shaped}: with
 * a path where it moves, and bare where it stays.
 *
 * <p>
 * The SDK's {@link cat.tabbie.sdk.rule.Rule rules} check every shape, when
 * a module compiles and again when the registry loads it, with the same
 * messages.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Shaped.RedefinitionSaysShaped.class, Shaped.BareOnlyOnRedefinition.class, Shaped.DefinitionHasPath.class,
    Shaped.RedefinitionChangesSomething.class, Shaped.PathNamesEachFolder.class, Shaped.PathStaysInside.class,
    Shaped.PlaceholdersKnown.class, Shaped.MovedPartNamesPatch.class, Shaped.ReadsFormOrPatch.class,
    Shaped.PatchReadByFolder.class, Shaped.PatchNotNested.class, Shaped.ListPerPatchNamesPatchAndEach.class,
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
   * <li>a patch's, its simple name with a lower-case first letter in
   * braces, such as {@code {world}}, makes the shape one per patch, and is
   * each one's name. It names a patch the shape's owner holds: one its
   * shapes read, such as
   * {@code Shaped.Folders.Of<World>}, whose folders are each a patch, named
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
     * @param <Interpreted> the form it is read in, or the patch it is one
     *                      of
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
     * each one of a patch.
     *
     * @param <Interpreted> the form each is read in, or the patch each is one
     *                      of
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
   */
  record RedefinitionSaysShaped() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  record BareOnlyOnRedefinition() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  @Require(BareOnlyOnRedefinition.class)
  record DefinitionHasPath() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  record RedefinitionChangesSomething() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      return layout.redefines().stream()
          .findFirst()
          .filter(redefined -> type.has(Shaped.class) && layout.written().isEmpty()
              && type.annotations().size() == 1
          && type.methods().isEmpty() && type.fields().isEmpty() && type.nested().isEmpty())
          .map(redefined -> Reason.Declaration.of(RedefinitionChangesSomething.class, type.display(),
              "%s redefines %s but changes nothing about it, so it says nothing.", redefined.type().display())
              .withFix(new Fix.Help("Give it a path, tracking or an install, or remove it.")));
    }
  }

  /**
   * A path names each folder in between, since 1.0 has no {@code ...}.
   */
  record PathNamesEachFolder() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  record PathStaysInside() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      return PathNamesEachFolder.odd(layout.written())
          .filter(odd -> !odd.equals("..."))
          .map(odd -> Reason.Declaration.of(PathStaysInside.class, type.display(), "%s's path \"%s\" has \"%s\".",
              String.join("/", layout.written()), odd)
              .withFix(new Fix.Help("A path stays inside where it's declared, so each part must be a plain name.")));
    }
  }

  /**
   * A path's only placeholders are {@value Shaped#NAME} and those of the Coat
   * kinds whose patches the shape's owner holds, such as {@code {world}}.
   */
  @Require({PathNamesEachFolder.class, PathStaysInside.class})
  record PlaceholdersKnown() implements Rule.Compile.Check {

    /**
     * What looks like a placeholder: a format such as {@code %s}, or a word
     * in braces, or a lone brace.
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("%.?|\\{[^}/]*}?|}");

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
                  : String.format("Write {name} for the node's own name, or %s for each patch's.",
                      String.join(" or ", known)))));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A patch's part given a path of its own names the patch with its Coat
   * kind's placeholder, so it is still one per patch.
   */
  @Require(PlaceholdersKnown.class)
  record MovedPartNamesPatch() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      boolean named = layout.patching() == Layout.Patching.NODE || layout.patching() == Layout.Patching.LIST;
      return layout.redefines().stream()
          .findFirst()
          .filter(moved -> !layout.written().isEmpty() && !named && layout.oneEach())
          .map(moved -> Reason.Declaration.of(MovedPartNamesPatch.class, type.display(),
              "%1$s gives %2$s a path of its own, and %2$s is part of each patch.", moved.type().display())
              .withFix(new Fix.Help(moved.patch()
                  .map(kind -> String.format("Name the patch in its path with %s.", Layout.placeholder(kind)))
                  .orElse("Name the patch in its path with its placeholder."))));
    }
  }

  /**
   * What a shape reads is a form or a patch.
   */
  record ReadsFormOrPatch() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      return layout.reads()
          .flatMap(Use::type)
          .filter(read -> !read.is(Form.class) && !read.is(Patch.class))
          .map(read -> Reason.Declaration.of(ReadsFormOrPatch.class, type.display(),
              "%s reads %s, which is neither a form nor a patch.", read.display())
              .withFix(new Fix.Help("Read a type extending Form, or one extending Patch.")));
    }
  }

  /**
   * Only a folder reads a patch, since each one is a folder.
   */
  @Require(ReadsFormOrPatch.class)
  record PatchReadByFolder() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      return layout.reads()
          .flatMap(Use::type)
          .filter(read -> read.is(Patch.class) && layout.kind().filter(kind -> !kind.folder()).isPresent())
          .map(read -> Reason.Declaration.of(PatchReadByFolder.class, type.display(),
              "%s reads %s, a patch, but it's a file, and each patch is a folder.", read.name())
              .withFix(new Fix.Help(String.format("Extend Shaped.Folder.Of<%1$s>, or Shaped.Folders.Of<%1$s>.",
                  read.name()))));
    }
  }

  /**
   * A shape makes itself one per patch only outside that patch: inside it,
   * or inside a shape one per patch of it, it is part of each one already.
   */
  @Require({MovedPartNamesPatch.class, PatchReadByFolder.class})
  record PatchNotNested() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      boolean named = (layout.patching() == Layout.Patching.NODE || layout.patching() == Layout.Patching.LIST)
          && !layout.written().isEmpty();
      boolean each = layout.eachPatch() && layout.many();
      Optional<Type> kind = named || each ? layout.patch() : Optional.empty();
      return layout.within()
          .filter(around -> kind.isPresent() && kind(around).filter(same -> same.is(kind.get())).isPresent())
          .map(around -> Reason.Declaration.of(PatchNotNested.class, type.display(),
              "%s is inside %s, which is %s, so it's already part of each %s.", around.type().display(),
              around.type().is(Patch.class) && around.kind().isEmpty() ? "a patch" : "one per patch",
              kind.get().name())
              .withFix(named
                  ? new Fix.Help(String.format("Remove %s from its path.", Layout.placeholder(kind.get())))
                  : new Fix.Help(String.format("Declare it outside %s.", around.type().display()))));
    }

    /**
     * Returns the patch a layout is one per: the patch itself, or the one a
     * shape is one per.
     *
     * @param around the layout
     * @return the patch, or empty when it is none
     */
    private static Optional<Type> kind(Layout around) {
      return around.type().is(Patch.class) && around.kind().isEmpty()
          ? Optional.of(around.type())
          : around.patch();
    }
  }

  /**
   * A list one per patch names the patch in a folder before its path's last
   * part, and each element with {@value Shaped#NAME} in the last.
   */
  @Require(PatchNotNested.class)
  record ListPerPatchNamesPatchAndEach() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      List<String> written = layout.written();
      List<Layout.Segment> segments = layout.path().segments();
      Optional<String> patch = segments.stream().map(Layout.Segment::patch).flatMap(Optional::stream).findFirst();
      if (written.isEmpty() || patch.isEmpty() || !layout.many()) {
        return Optional.empty();
      }
      boolean named = written.getLast().contains(NAME)
          && segments.subList(0, segments.size() - 1).stream().anyMatch(each -> each.patch().isPresent());
      String placeholder = String.format("{%s}", patch.get());
      String base = written.getFirst().replace(NAME, "").replace(placeholder, "").replaceAll("^_+|_+$", "");
      String example = String.format("\"%s_%s\", \"%s\"", placeholder, base.isEmpty() ? "list" : base, NAME);
      return named
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(ListPerPatchNamesPatchAndEach.class, type.display(), """
              %s is one list per patch, so its path names the patch with %s in a folder before the last part, and \
              each %s with {name} in the last, such as {%s}.""", placeholder, layout.kind().orElseThrow().noun(),
              example));
    }
  }

  /**
   * A path holds each placeholder once at most, and each part one at most.
   */
  @Require(MovedPartNamesPatch.class)
  record OnePlaceholderAtMost() implements Rule.Compile.Check {

    /**
     * A placeholder: a word in braces.
     */
    private static final Pattern WORD = Pattern.compile("\\{[^}/]+}");

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  @Require(MovedPartNamesPatch.class)
  record PlaceholderInLastPart() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   * apart, with {@value Shaped#NAME}: each patch's name, where each is a
   * patch.
   */
  @Require(MovedPartNamesPatch.class)
  record ManyNamesEach() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      boolean perPatch = layout.path().segments().stream().anyMatch(each -> each.patch().isPresent());
      if (layout.written().isEmpty() || perPatch || !layout.many()) {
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
   */
  @Require(MovedPartNamesPatch.class)
  record NameLeavesOutExtension() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
   */
  @Require(MovedPartNamesPatch.class)
  record ExtensionReadByForm() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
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
