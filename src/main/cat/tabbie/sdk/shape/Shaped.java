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
import java.util.regex.Pattern;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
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
@Ruled({Path.Finds.class, Redefined.Finds.class, Interpreted.Finds.class, Perpatch.Finds.class, Kept.Finds.class,
    Located.Finds.class, Shaped.RedefinitionSaysShaped.class, Shaped.BareOnlyOnRedefinition.class,
    Shaped.DefinitionHasPath.class,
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
   * A kind of shape, which every shape extends through one of the four here:
   * one file or folder, or a list of either.
   */
  @Ruled(Shaped.class)
  interface Kind {

    /**
     * Whether a type is a shape, or has one nested in it.
     *
     * @param type the type
     * @return true when it does
     */
    static boolean within(@NonNull Type type) {
      return type.is(Kind.class) || type.nested().stream().anyMatch(Kind::within);
    }
  }

  /**
   * One file.
   */
  interface File extends Kind {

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
  interface Folder extends Kind {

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
  interface Files extends Kind {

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
  interface Folders extends Kind {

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
   * Every redefinition carries {@code @Shaped}, so readers can see it.
   *
   * @param redefined the shapes it redefines
   */
  record RedefinitionSaysShaped(@Require(Redefined.Finds.class) @NonNull Redefined redefined)
      implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element.has(Shaped.class)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(RedefinitionSaysShaped.class, element.display(), "%s redefines %s.",
              redefined.shapes().getFirst().display())
              .withFix(new Fix.Add("@Shaped",
                  "so readers can see it: bare where it stays, with a path where it moves")));
    }
  }

  /**
   * A bare {@code @Shaped}, which marks a redefinition, sits only on a shape
   * that redefines one.
   *
   * @param path      the path it writes, if any
   * @param redefined the shapes it redefines, if any
   */
  record BareOnlyOnRedefinition(
      @Require(Path.Finds.class) @NonNull Optional<Path> path,
      @Require(Redefined.Finds.class) @NonNull Optional<Redefined> redefined) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && type.is(Kind.class) && type.has(Shaped.class)
          && path.isEmpty() && redefined.isEmpty()
              ? Optional.of(Reason.Declaration.of(BareOnlyOnRedefinition.class, type.display(),
                  "%s has @Shaped without a path, which marks a redefinition, but it redefines no shape.")
                  .withFix(new Fix.Help("Give it a path.")))
              : Optional.empty();
    }
  }

  /**
   * A shape that redefines none writes its own path, so its name never
   * follows the type's. The kinds here are no shapes themselves.
   *
   * @param path      the path it writes, if any
   * @param redefined the shapes it redefines, if any
   */
  @Require(BareOnlyOnRedefinition.class)
  record DefinitionHasPath(
      @Require(Path.Finds.class) @NonNull Optional<Path> path,
      @Require(Redefined.Finds.class) @NonNull Optional<Redefined> redefined) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && type.is(Kind.class) && !type.outermost().isExactly(Shaped.class)
          && path.isEmpty() && redefined.isEmpty()
              ? Optional.of(Reason.Declaration.of(DefinitionHasPath.class, type.display(),
                  "%s is a %s shape that redefines none, so it needs a path of its own.",
                  type.is(Folder.class) || type.is(Folders.class) ? "folder" : "file")
                  .withFix(new Fix.Add("@Shaped", "with its path")))
              : Optional.empty();
    }
  }

  /**
   * A bare redefinition changes something about what it redefines.
   *
   * @param redefined the shapes it redefines
   * @param path      the path it writes, if any
   */
  record RedefinitionChangesSomething(
      @Require(Redefined.Finds.class) @NonNull Redefined redefined,
      @Require(Path.Finds.class) @NonNull Optional<Path> path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && type.has(Shaped.class) && path.isEmpty()
          && type.annotations().size() == 1 && type.methods().isEmpty() && type.fields().isEmpty()
          && type.nested().isEmpty()
              ? Optional.of(Reason.Declaration.of(RedefinitionChangesSomething.class, type.display(),
                  "%s redefines %s but changes nothing about it, so it says nothing.",
                  redefined.shapes().getFirst().display())
                  .withFix(new Fix.Help("Give it a path, tracking or an install, or remove it.")))
              : Optional.empty();
    }
  }

  /**
   * A path names each folder on the way: {@code ...}, for folders in between,
   * isn't supported.
   *
   * @param path the path it writes
   */
  record PathNamesEachFolder(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return odd(path)
          .filter("..."::equals)
          .map(odd -> Reason.Declaration.of(PathNamesEachFolder.class, element.display(),
              "%s's path \"%s\" has \"...\" for folders in between, which 1.0 doesn't support.", path.shown())
              .withFix(new Fix.Help("Declare each folder as a shape and nest them.")));
    }

    /**
     * Finds the first part that is no plain name.
     *
     * @param path the path
     * @return the part, or empty when each is a plain name
     */
    static Optional<String> odd(@NonNull Path path) {
      return path.parts().stream()
          .filter(part -> part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("...")
              || part.contains("/") || part.contains("\\"))
          .findFirst();
    }
  }

  /**
   * A path stays inside where it is declared: each part is a plain name.
   *
   * @param path the path it writes
   */
  record PathStaysInside(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return PathNamesEachFolder.odd(path)
          .filter(odd -> !odd.equals("..."))
          .map(odd -> Reason.Declaration.of(PathStaysInside.class, element.display(), "%s's path \"%s\" has \"%s\".",
              path.shown(), odd)
              .withFix(new Fix.Help("A path stays inside where it's declared, so each part must be a plain name.")));
    }
  }

  /**
   * Each placeholder in a path is {@value Shaped#NAME}, or that of a patch
   * the shape's owner holds.
   *
   * @param path the path it writes
   */
  @Require({PathNamesEachFolder.class, PathStaysInside.class})
  record PlaceholdersKnown(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    private static final Pattern PLACEHOLDER = Pattern.compile("%.?|\\{[^}/]*}?|}");

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      List<String> known = Perpatch.held(type).stream().map(Perpatch::placeholder).toList();
      return PLACEHOLDER.matcher(path.shown()).results()
          .map(MatchResult::group)
          .filter(each -> !each.equals(NAME) && !known.contains(each))
          .findFirst()
          .map(each -> Reason.Declaration.of(PlaceholdersKnown.class, type.display(),
              "%s's path \"%s\" has %s, which isn't a placeholder.", path.shown(), each)
              .withFix(new Fix.Help(known.isEmpty()
                  ? "Write {name} for the node's own name."
                  : String.format("Write {name} for the node's own name, or %s for each patch's.",
                      String.join(" or ", known)))));
    }
  }

  /**
   * A redefinition moving a shape that is one per patch names the patch in
   * its new path.
   *
   * @param path      the path it writes
   * @param redefined the shapes it redefines, if any
   */
  @Require(PlaceholdersKnown.class)
  record MovedPartNamesPatch(
      @Require(Path.Finds.class) @NonNull Path path,
      @Require(Redefined.Finds.class) @NonNull Optional<Redefined> redefined) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type) || Perpatch.named(type).isPresent() || !Perpatch.redefined(type)) {
        return Optional.empty();
      }
      return redefined.map(each -> each.shapes().getFirst())
          .map(moved -> Reason.Declaration.of(MovedPartNamesPatch.class, type.display(),
              "%1$s gives %2$s a path of its own, and %2$s is part of each patch.", moved.display())
              .withFix(new Fix.Help(Perpatch.of(moved)
                  .map(each -> String.format("Name the patch in its path with %s.", Perpatch.placeholder(each.patch())))
                  .orElse("Name the patch in its path with its placeholder."))));
    }
  }

  /**
   * A shape is read as a form, or as a patch.
   */
  record ReadsFormOrPatch() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return Interpreted.own(type)
          .filter(read -> !read.is(Form.class) && !read.is(Patch.class))
          .map(read -> Reason.Declaration.of(ReadsFormOrPatch.class, type.display(),
              "%s reads %s, which is neither a form nor a patch.", read.display())
              .withFix(new Fix.Help("Read a type extending Form, or one extending Patch.")));
    }
  }

  /**
   * Only a folder is read as a patch, since each patch is one.
   */
  @Require(ReadsFormOrPatch.class)
  record PatchReadByFolder() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.is(File.class) && !type.is(Files.class)) {
        return Optional.empty();
      }
      return Interpreted.own(type)
          .filter(read -> read.is(Patch.class))
          .map(read -> Reason.Declaration.of(PatchReadByFolder.class, type.display(),
              "%s reads %s, a patch, but it's a file, and each patch is a folder.", read.name())
              .withFix(new Fix.Help(String.format("Extend Shaped.Folder.Of<%1$s>, or Shaped.Folders.Of<%1$s>.",
                  read.name()))));
    }
  }

  /**
   * A shape one per patch isn't inside one per the same patch already.
   *
   * @param each the patch it is one per
   * @param path the path it writes, if any
   */
  @Require(PatchReadByFolder.class)
  record PatchNotNested(
      @Require(Perpatch.Finds.class) @NonNull Perpatch each,
      @Require(Path.Finds.class) @NonNull Optional<Path> path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      boolean named = switch (each.how()) {
        case NODE, LIST -> path.isPresent();
        case EACH, PART -> false;
      };
      boolean listed = Perpatch.each(type) && (type.is(Files.class) || type.is(Folders.class));
      return each.inside()
          .filter(around -> named || listed)
          .filter(around -> Perpatch.holding(around).filter(same -> same.is(each.patch())).isPresent())
          .map(around -> Reason.Declaration.of(PatchNotNested.class, type.display(),
              "%s is inside %s, which is %s, so it's already part of each %s.", around.display(),
              Perpatch.patch(around) && !around.is(Kind.class) ? "a patch" : "one per patch", each.patch().name())
              .withFix(named
                  ? new Fix.Help(String.format("Remove %s from its path.", Perpatch.placeholder(each.patch())))
                  : new Fix.Help(String.format("Declare it outside %s.", around.display()))));
    }
  }

  /**
   * One list per patch names the patch in a folder before the last part, and
   * each node in it in the last.
   *
   * @param path the path it writes
   */
  @Require({PlaceholdersKnown.class, PatchNotNested.class})
  record ListPerPatchNamesPatchAndEach(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<String> patch = Path.patch(path.shown());
      if (!(element instanceof Type type) || patch.isEmpty() || !type.is(Files.class) && !type.is(Folders.class)) {
        return Optional.empty();
      }
      List<String> parts = path.parts();
      if (parts.getLast().contains(NAME)
          && parts.subList(0, parts.size() - 1).stream().anyMatch(part -> Path.patch(part).isPresent())) {
        return Optional.empty();
      }
      String base = parts.getFirst().replace(NAME, "").replace(patch.get(), "").replaceAll("^_+|_+$", "");
      return Optional.of(Reason.Declaration.of(ListPerPatchNamesPatchAndEach.class, type.display(), """
          %s is one list per patch, so its path names the patch with %s in a folder before the last part, and \
          each %s with {name} in the last, such as {%s}.""", patch.get(), type.is(Folders.class) ? "folder" : "file",
          String.format("\"%s_%s\", \"%s\"", patch.get(), base.isEmpty() ? "list" : base, NAME)));
    }
  }

  /**
   * Each part of a path has one placeholder at most, and each is written
   * once.
   *
   * @param path the path it writes
   */
  @Require(MovedPartNamesPatch.class)
  record OnePlaceholderAtMost(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      List<String> found = Path.placeholders(path.shown());
      return found.stream().distinct().count() < found.size()
          || path.parts().stream().anyMatch(part -> Path.placeholders(part).size() > 1)
              ? Optional.of(Reason.Declaration.of(OnePlaceholderAtMost.class, element.display(),
                  "%s's path \"%s\" has more than one placeholder where one goes.", path.shown())
                  .withFix(new Fix.Help("Name each part with one placeholder at most, and each once.")))
              : Optional.empty();
    }
  }

  /**
   * Only the last part of a path takes {@value Shaped#NAME}.
   *
   * @param path the path it writes
   */
  @Require(MovedPartNamesPatch.class)
  record PlaceholderInLastPart(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return path.parts().subList(0, path.parts().size() - 1).stream().anyMatch(part -> part.contains(NAME))
          ? Optional.of(Reason.Declaration.of(PlaceholderInLastPart.class, element.display(),
              "%s has {name} before the last part of \"%s\".", path.shown())
              .withFix(new Fix.Help(
                  "Only the last part takes {name}, so declare that folder as a shape and nest this one in it.")))
          : Optional.empty();
    }
  }

  /**
   * A list of files or folders tells each apart by {@value Shaped#NAME}.
   *
   * @param path the path it writes
   */
  @Require(MovedPartNamesPatch.class)
  record ManyNamesEach(@Require(Path.Finds.class) @NonNull Path path) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && (type.is(Files.class) || type.is(Folders.class))
          && Path.patch(path.shown()).isEmpty() && !path.parts().getLast().contains(NAME)
              ? Optional.of(Reason.Declaration.of(ManyNamesEach.class, type.display(),
                  "%s extends Shaped.%s, so its path needs %s in the last part, such as \"%s/%s\".",
                  type.is(Files.class) ? "Files" : "Folders", NAME, path.shown(), NAME))
              : Optional.empty();
    }
  }

  /**
   * A path leaves out the extension its form adds.
   *
   * @param path the path it writes
   * @param read what it is read as
   */
  @Require(MovedPartNamesPatch.class)
  record NameLeavesOutExtension(
      @Require(Path.Finds.class) @NonNull Path path,
      @Require(Interpreted.Finds.class) @NonNull Interpreted read) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      String last = path.parts().getLast();
      return read.extensions().stream()
          .filter(extension -> last.endsWith(String.format(".%s", extension)))
          .findFirst()
          .map(extension -> {
            String stem = last.substring(0, last.length() - extension.length() - 1);
            return Reason.Declaration.of(NameLeavesOutExtension.class, element.display(),
                "%s names its file %s, but %s adds the extension itself.", last, read.as().name())
                .withFix(new Fix.Write(extension.equals(read.extensions().getFirst())
                    ? String.format("@Shaped(\"%s\")", stem)
                    : String.format("@Shaped(value = \"%s\", extension = \"%s\")", stem, extension)));
          });
    }
  }

  /**
   * An extension a shape names is one its form reads.
   *
   * @param path the path it writes
   * @param read what it is read as
   */
  @Require(MovedPartNamesPatch.class)
  record ExtensionReadByForm(
      @Require(Path.Finds.class) @NonNull Path path,
      @Require(Interpreted.Finds.class) @NonNull Interpreted read) implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element.annotation(Shaped.class)
          .flatMap(shaped -> shaped.string("extension"))
          .filter(strict -> !read.extensions().isEmpty() && !read.extensions().contains(strict))
          .map(strict -> Reason.Declaration.of(ExtensionReadByForm.class, element.display(),
              "%1$s asks for .%2$s, but its form, %3$s, reads %4$s.", strict, read.as().name(),
              listed(read.extensions()))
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
