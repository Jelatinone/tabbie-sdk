package cat.tabbie.sdk.shape;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Requirable;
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
 * ({@link Install @Install}), that it is kept
 * ({@link Tracked @Tracked}), or that it is one per patch, by naming the
 * patch in its path. Anything no shape mentions is scratch.
 *
 * <p>
 * A shape's path continues the path of the shape it is nested in. A shape
 * nested directly in a registered type, or in a plain interface grouping
 * declarations, starts at its root: a Cat's folder for a distribution or a
 * family, or each one's folder for a {@link Patch patch}. An interface
 * extending a registered type or a shape, neither registered nor carrying
 * {@code @Shaped} itself, {@link Added adds to} it: it is that type with
 * more, wherever it is written, and a shape nested in it is laid out inside
 * what it adds to. So a family's {@code interface Worlds extends World} lays
 * out what it holds in each World, and
 * {@code interface EulaOnStart extends Eula, Moment<Start>} is the file, with
 * what happens at a {@link cat.tabbie.sdk.moment.Call call}, and no shape of
 * its own. A shape extending another with {@code @Shaped} redefines it, by
 * identity: where it is, how it is kept, when it applies; with a path where it
 * moves, and bare where it stays.
 *
 * <p>
 * The SDK's {@link cat.tabbie.sdk.rule.Rule rules} check every shape, when
 * a module compiles and again when the registry loads it, with the same
 * messages.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Path.Finds.class, Redefined.Finds.class, Added.Finds.class, Interpreted.Finds.class, Perpatch.Finds.class,
    Kept.Finds.class, Located.Finds.class, Shaped.BareOnlyOnRedefinition.class, Shaped.DefinitionHasPath.class,
    Shaped.RedefinitionChangesSomething.class, Shaped.PathNamesEachFolder.class, Shaped.PathStaysInside.class,
    Shaped.PlaceholdersKnown.class, Shaped.PlaceholderNamesOnePatch.class, Shaped.MovedPartNamesPatch.class,
    Shaped.ReadsFormOrPatch.class, Shaped.PatchReadByFolder.class, Shaped.PatchNotNested.class,
    Shaped.ListPerPatchNamesPatchAndEach.class, Shaped.OnePlaceholderAtMost.class, Shaped.PlaceholderInLastPart.class,
    Shaped.ManyNamesEach.class, Shaped.NameLeavesOutExtension.class, Shaped.ExtensionReadByForm.class,
    Shaped.NotOverridden.class, Shaped.FormMadeAutomatically.class})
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
   * The placeholder for a node's own name.
   */
  String NAME = "{name}";

  /**
   * A place in a Cat's tree, which every shape is, through one of the four
   * here: one file or folder, or a list of either. A moment's need takes a
   * shape itself, naming it with {@link Require @Require}.
   */
  @Ruled(Shaped.class)
  interface Place extends Requirable {

    /**
     * Whether a type is a shape, or has one nested in it.
     *
     * @param type the type
     * @return true when it does
     */
    static boolean within(@NonNull Type type) {
      return type.is(Place.class) || type.nested().stream().anyMatch(Place::within);
    }
  }

  /**
   * One file.
   */
  interface File extends Place {

    /**
     * Returns the file's node in the Cat. The runner implements it.
     *
     * @return the file's node
     */
    @NonNull
    Node.File node();

    /**
     * Returns the file's name as its shape has it: what {@value Shaped#NAME}
     * stands for in its path, which tells it apart in a list and finds it
     * with {@link Files#file(String)}, or, in a path without one, its node's
     * name less the extension. The runner implements it.
     *
     * @return the name, such as {@code 1.12.2-14.23.5.2860} for
     *         {@code forge-1.12.2-14.23.5.2860.jar} in a path
     *         {@code forge-{name}}
     */
    @NonNull
    String name();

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
       * Returns the file read in its form, made by the factory the form marks
       * {@link Form.Auto @Form.Auto}. The runner implements it.
       *
       * @return the form, bound to the file's node
       * @throws IOException as the factory throws, such as when the file isn't
       *                     in the form
       */
      @NonNull
      Interpreted form() throws IOException;

      /**
       * Reads the file in its form made another way: by any factory making it
       * from a shape, such as {@code Text.in(charset)} or a lambda.
       *
       * @param factory makes the form from the file's node
       * @return the form, bound to the node
       * @throws IOException as the factory throws, such as when the file isn't
       *                     in the form
       */
      @NonNull
      default Interpreted form(@NonNull Form.Factory<? extends Interpreted> factory) throws IOException {
        return factory.of(node());
      }
    }
  }

  /**
   * One folder.
   */
  interface Folder extends Place {

    /**
     * Returns the folder's node in the Cat. The runner implements it.
     *
     * @return the folder's node
     */
    @NonNull
    Node.Directory node();

    /**
     * Returns the folder's name as its shape has it: what
     * {@value Shaped#NAME} stands for in its path, which tells it apart in a
     * list and finds it with {@link Folders#folder(String)}, or, in a path
     * without one, its node's name. The runner implements it.
     *
     * @return the name, such as {@code survival} for {@code worlds/survival}
     *         in a path {@code worlds/{name}}
     */
    @NonNull
    String name();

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
       * Returns the folder read in its form, made by the factory the form marks
       * {@link Form.Auto @Form.Auto}, or the patch it is one of. The runner
       * implements it.
       *
       * @return the form, bound to the folder's node, or the patch
       * @throws IOException as the factory throws, such as when the folder
       *                     isn't in the form
       */
      @NonNull
      Interpreted form() throws IOException;

      /**
       * Reads the folder in its form made another way: by any factory making
       * it from a shape, such as a lambda. A folder one of a patch is that
       * patch, which {@link #form()} gives.
       *
       * @param factory makes the form from the folder's node
       * @return the form, bound to the node
       * @throws IOException as the factory throws, such as when the folder
       *                     isn't in the form
       */
      @NonNull
      default Interpreted form(@NonNull Form.Factory<? extends Interpreted> factory) throws IOException {
        return factory.of(node());
      }
    }
  }

  /**
   * Every file its {@value Shaped#NAME} matches, each told apart by its
   * {@link File#name() name}.
   */
  interface Files extends Place {

    /**
     * Returns every file there. The runner implements it.
     *
     * @return the files, empty when none is there
     */
    @NonNull
    Set<? extends File> files();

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
      Set<File.Of<Interpreted>> files();

      @Override
      @NonNull
      File.Of<Interpreted> file(@NonNull String name);
    }
  }

  /**
   * Every folder its {@value Shaped#NAME} matches, each told apart by its
   * {@link Folder#name() name}.
   */
  interface Folders extends Place {

    /**
     * Returns every folder there. The runner implements it.
     *
     * @return the folders, empty when none is there
     */
    @NonNull
    Set<? extends Folder> folders();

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
      Set<Folder.Of<Interpreted>> folders();

      @Override
      @NonNull
      Folder.Of<Interpreted> folder(@NonNull String name);
    }
  }

  /**
   * A bare {@code @Shaped}, which marks a redefinition, sits only on a shape
   * that redefines one.
   *
   * @param paths         the path each shape writes
   * @param redefinitions the shapes each type redefines
   */
  record BareOnlyOnRedefinition(
      @Require(Path.Finds.class) @NonNull Relation<Path> paths,
      @Require(Redefined.Finds.class) @NonNull Relation<Redefined> redefinitions) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && type.is(Place.class) && type.has(Shaped.class)
          && paths.about(type).isEmpty() && redefinitions.about(type).isEmpty()
              ? Outcome.refused(Reason.Declaration.of(BareOnlyOnRedefinition.class, type.display(),
                  "%s has @Shaped without a path, which marks a redefinition, but it redefines no shape.")
                  .withFix(new Fix.Help("Give it a path.")))
              : Outcome.holds();
    }
  }

  /**
   * A shape that redefines none writes its own path, so its name never
   * follows the type's. The kinds here are no shapes themselves, and nor is a
   * type adding to a shape.
   *
   * @param paths         the path each shape writes
   * @param redefinitions the shapes each type redefines
   * @param additions     the shapes each type adds to
   */
  @Require(BareOnlyOnRedefinition.class)
  record DefinitionHasPath(
      @Require(Path.Finds.class) @NonNull Relation<Path> paths,
      @Require(Redefined.Finds.class) @NonNull Relation<Redefined> redefinitions,
      @Require(Added.Finds.class) @NonNull Relation<Added> additions) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && type.is(Place.class) && !type.outermost().isExactly(Shaped.class)
          && paths.about(type).isEmpty() && redefinitions.about(type).isEmpty() && additions.about(type).isEmpty()
              ? Outcome.refused(Reason.Declaration.of(DefinitionHasPath.class, type.display(),
                  "%s is a %s shape that redefines none, so it needs a path of its own.",
                  type.is(Folder.class) || type.is(Folders.class) ? "folder" : "file")
                  .withFix(new Fix.Add("@Shaped", "with its path")))
              : Outcome.holds();
    }
  }

  /**
   * A bare redefinition changes something about what it redefines.
   *
   * @param redefinitions the shapes each type redefines
   * @param paths         the path each shape writes
   */
  @Require(Redefined.Finds.class)
  record RedefinitionChangesSomething(
      @Require(Redefined.Finds.class) @NonNull Relation<Redefined> redefinitions,
      @Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(redefinitions.about(element)
          .filter(redefined -> element instanceof Type type && type.has(Shaped.class) && paths.about(type).isEmpty()
              && type.annotations().size() == 1 && type.methods().isEmpty() && type.fields().isEmpty()
              && type.nested().isEmpty())
          .map(redefined -> Reason.Declaration.of(RedefinitionChangesSomething.class, element.display(),
              "%s redefines %s but changes nothing about it, so it says nothing.",
              redefined.shapes().getFirst().display())
              .withFix(new Fix.Help("Give it a path, tracking or an install, or remove it."))));
    }
  }

  /**
   * A path names each folder on the way: {@code ...}, for folders in between,
   * isn't supported.
   *
   * @param paths the path each shape writes
   */
  @Require(Path.Finds.class)
  record PathNamesEachFolder(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(paths.about(element).flatMap(path -> odd(path)
          .filter("..."::equals)
          .map(odd -> Reason.Declaration.of(PathNamesEachFolder.class, element.display(),
              "%s's path \"%s\" has \"...\" for folders in between, which 1.0 doesn't support.", path.shown())
              .withFix(new Fix.Help("Declare each folder as a shape and nest them.")))));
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
   * @param paths the path each shape writes
   */
  @Require(Path.Finds.class)
  record PathStaysInside(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(paths.about(element).flatMap(path -> PathNamesEachFolder.odd(path)
          .filter(odd -> !odd.equals("..."))
          .map(odd -> Reason.Declaration.of(PathStaysInside.class, element.display(), "%s's path \"%s\" has \"%s\".",
              path.shown(), odd)
              .withFix(new Fix.Help("A path stays inside where it's declared, so each part must be a plain name.")))));
    }
  }

  /**
   * Each placeholder in a path is {@value Shaped#NAME}, or that of a patch
   * the shape's owner holds.
   *
   * @param paths the path each shape writes
   */
  @Require({PathNamesEachFolder.class, PathStaysInside.class, Path.Finds.class})
  record PlaceholdersKnown(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    private static final Pattern PLACEHOLDER = Pattern.compile("%.?|\\{[^}/]*}?|}");

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Path> found = paths.about(element);
      if (!(element instanceof Type type) || found.isEmpty()) {
        return Outcome.holds();
      }
      Path path = found.get();
      List<String> known = Perpatch.held(type).stream().map(Perpatch::placeholder).distinct().sorted().toList();
      return Outcome.Verdict.of(PLACEHOLDER.matcher(path.shown()).results()
          .map(MatchResult::group)
          .filter(each -> !each.equals(NAME) && !known.contains(each))
          .findFirst()
          .map(each -> Reason.Declaration.of(PlaceholdersKnown.class, type.display(),
              "%s's path \"%s\" has %s, which isn't a placeholder.", path.shown(), each)
              .withFix(new Fix.Help(known.isEmpty()
                  ? "Write {name} for the node's own name."
                  : String.format("Write {name} for the node's own name, or %s for each patch's.",
                      String.join(" or ", known))))));
    }
  }

  /**
   * A placeholder in a path stands for one patch. Two patches the shape's
   * owner holds may share a simple name, and so a placeholder, and then it
   * could stand for either, so the shape is one per neither.
   *
   * @param paths the path each shape writes
   */
  @Require({PlaceholdersKnown.class, Path.Finds.class})
  record PlaceholderNamesOnePatch(@Require(Path.Finds.class) @NonNull Relation<Path> paths)
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Path> found = paths.about(element);
      if (!(element instanceof Type type) || found.isEmpty()) {
        return Outcome.holds();
      }
      Path path = found.get();
      Optional<String> placeholder = Path.patch(path.shown());
      List<String> patches = placeholder.stream()
          .flatMap(named -> Perpatch.held(type).stream().filter(each -> Perpatch.placeholder(each).equals(named)))
          .map(Type::display)
          .sorted()
          .toList();
      if (patches.size() < 2) {
        return Outcome.holds();
      }
      return Outcome.refused(Reason.Declaration.of(PlaceholderNamesOnePatch.class, type.display(),
          "%s's path \"%s\" has %s, which %s share, so it could be one per %s.", path.shown(), placeholder.get(),
          String.format("%s and %s", String.join(", ", patches.subList(0, patches.size() - 1)), patches.getLast()),
          patches.size() == 2 ? "either" : "any of them")
          .withFix(new Fix.Help(String.format(
              "Write it inside an interface extending the patch it's for, or let %s hold only one of them.",
              type.outermost().display()))));
    }
  }

  /**
   * A redefinition moving a shape that is one per patch names the patch in
   * its new path.
   *
   * @param paths         the path each shape writes
   * @param redefinitions the shapes each type redefines
   */
  @Require({PlaceholdersKnown.class, Path.Finds.class})
  record MovedPartNamesPatch(
      @Require(Path.Finds.class) @NonNull Relation<Path> paths,
      @Require(Redefined.Finds.class) @NonNull Relation<Redefined> redefinitions) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || paths.about(type).isEmpty() || Perpatch.named(type).isPresent()
          || !Perpatch.redefined(type)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(redefinitions.about(type)
          .map(each -> each.shapes().getFirst())
          .map(moved -> Reason.Declaration.of(MovedPartNamesPatch.class, type.display(),
              "%1$s gives %2$s a path of its own, and %2$s is part of each patch.", moved.display())
              .withFix(new Fix.Help(Perpatch.of(moved)
                  .map(each -> String.format("Name the patch in its path with %s.", Perpatch.placeholder(each.patch())))
                  .orElse("Name the patch in its path with its placeholder.")))));
    }
  }

  /**
   * A shape is read as a form, or as a patch.
   */
  record ReadsFormOrPatch() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(Interpreted.own(type)
          .filter(read -> !read.is(Form.class) && !read.is(Patch.class))
          .map(read -> Reason.Declaration.of(ReadsFormOrPatch.class, type.display(),
              "%s reads %s, which is neither a form nor a patch.", read.display())
              .withFix(new Fix.Help("Read a type extending Form, or one extending Patch."))));
    }
  }

  /**
   * A shape read in a form is made by {@code form()}, with the factory its
   * form marks {@link Form.Auto @Form.Auto}, so the form marks one.
   */
  @Require(ReadsFormOrPatch.class)
  record FormMadeAutomatically() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(Interpreted.own(type)
          .filter(read -> read.is(Form.class) && read.methods().stream().noneMatch(each -> each.has(Form.Auto.class)))
          .map(read -> Reason.Declaration.of(FormMadeAutomatically.class, type.display(),
              "%s reads %s, which marks no factory with @Form.Auto, so form() can't make it.", read.name())
              .withFix(new Fix.Help(String.format("Mark the public static method making %s from a shape with "
                  + "@Form.Auto.", read.name())))));
    }
  }

  /**
   * Only a folder is read as a patch, since each patch is one.
   */
  @Require(ReadsFormOrPatch.class)
  record PatchReadByFolder() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.is(File.class) && !type.is(Files.class)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(Interpreted.own(type)
          .filter(read -> read.is(Patch.class))
          .map(read -> Reason.Declaration.of(PatchReadByFolder.class, type.display(),
              "%s reads %s, a patch, but it's a file, and each patch is a folder.", read.name())
              .withFix(new Fix.Help(String.format("Extend Shaped.Folder.Of<%1$s>, or Shaped.Folders.Of<%1$s>.",
                  read.name())))));
    }
  }

  /**
   * A shape one per patch isn't inside one per the same patch already.
   *
   * @param perpatches the patch each shape is one per
   * @param paths      the path each shape writes
   */
  @Require({PatchReadByFolder.class, Perpatch.Finds.class})
  record PatchNotNested(
      @Require(Perpatch.Finds.class) @NonNull Relation<Perpatch> perpatches,
      @Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Perpatch> found = perpatches.about(element);
      if (!(element instanceof Type type) || found.isEmpty()) {
        return Outcome.holds();
      }
      Perpatch each = found.get();
      boolean named = switch (each.how()) {
        case NODE, LIST -> paths.about(type).isPresent();
        case EACH, PART -> false;
      };
      boolean listed = Perpatch.each(type) && (type.is(Files.class) || type.is(Folders.class));
      return Outcome.Verdict.of(each.inside()
          .filter(around -> named || listed)
          .filter(around -> Perpatch.holding(around).filter(same -> same.is(each.patch())).isPresent())
          .map(around -> Reason.Declaration.of(PatchNotNested.class, type.display(),
              "%s is inside %s, which is %s, so it's already part of each %s.", around.display(),
              Perpatch.patch(around) && !around.is(Place.class) ? "a patch" : "one per patch", each.patch().name())
              .withFix(named
                  ? new Fix.Help(String.format("Remove %s from its path.", Perpatch.placeholder(each.patch())))
                  : new Fix.Help(String.format("Declare it outside %s.", around.display())))));
    }
  }

  /**
   * One list per patch names the patch in a folder before the last part, and
   * each node in it in the last.
   *
   * @param paths the path each shape writes
   */
  @Require({PlaceholdersKnown.class, PatchNotNested.class, Path.Finds.class})
  record ListPerPatchNamesPatchAndEach(@Require(Path.Finds.class) @NonNull Relation<Path> paths)
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Path> found = paths.about(element);
      Optional<String> patch = found.flatMap(path -> Path.patch(path.shown()));
      if (!(element instanceof Type type) || patch.isEmpty() || !type.is(Files.class) && !type.is(Folders.class)) {
        return Outcome.holds();
      }
      List<String> parts = found.get().parts();
      if (parts.getLast().contains(NAME)
          && parts.subList(0, parts.size() - 1).stream().anyMatch(part -> Path.patch(part).isPresent())) {
        return Outcome.holds();
      }
      String base = parts.getFirst().replace(NAME, "").replace(patch.get(), "").replaceAll("^_+|_+$", "");
      return Outcome.refused(Reason.Declaration.of(ListPerPatchNamesPatchAndEach.class, type.display(), """
          %s is one list per patch, so its path names the patch with %s in a folder before the last part, and \
          each %s with {name} in the last, such as {%s}.""", patch.get(), type.is(Folders.class) ? "folder" : "file",
          String.format("\"%s_%s\", \"%s\"", patch.get(), base.isEmpty() ? "list" : base, NAME)));
    }
  }

  /**
   * Each part of a path has one placeholder at most, and each is written
   * once.
   *
   * @param paths the path each shape writes
   */
  @Require({MovedPartNamesPatch.class, Path.Finds.class})
  record OnePlaceholderAtMost(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(paths.about(element)
          .filter(path -> Path.placeholders(path.shown()).stream().distinct().count()
              < Path.placeholders(path.shown()).size()
              || path.parts().stream().anyMatch(part -> Path.placeholders(part).size() > 1))
          .map(path -> Reason.Declaration.of(OnePlaceholderAtMost.class, element.display(),
              "%s's path \"%s\" has more than one placeholder where one goes.", path.shown())
              .withFix(new Fix.Help("Name each part with one placeholder at most, and each once."))));
    }
  }

  /**
   * Only the last part of a path takes {@value Shaped#NAME}.
   *
   * @param paths the path each shape writes
   */
  @Require({MovedPartNamesPatch.class, Path.Finds.class})
  record PlaceholderInLastPart(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(paths.about(element)
          .filter(path -> path.parts().subList(0, path.parts().size() - 1).stream()
              .anyMatch(part -> part.contains(NAME)))
          .map(path -> Reason.Declaration.of(PlaceholderInLastPart.class, element.display(),
              "%s has {name} before the last part of \"%s\".", path.shown())
              .withFix(new Fix.Help(
                  "Only the last part takes {name}, so declare that folder as a shape and nest this one in it."))));
    }
  }

  /**
   * A list of files or folders tells each apart by {@value Shaped#NAME}.
   *
   * @param paths the path each shape writes
   */
  @Require({MovedPartNamesPatch.class, Path.Finds.class})
  record ManyNamesEach(@Require(Path.Finds.class) @NonNull Relation<Path> paths) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && (type.is(Files.class) || type.is(Folders.class))
          ? Outcome.Verdict.of(paths.about(type)
              .filter(path -> Path.patch(path.shown()).isEmpty() && !path.parts().getLast().contains(NAME))
              .map(path -> Reason.Declaration.of(ManyNamesEach.class, type.display(),
                  "%s extends Shaped.%s, so its path needs %s in the last part, such as \"%s/%s\".",
                  type.is(Files.class) ? "Files" : "Folders", NAME, path.shown(), NAME)))
          : Outcome.holds();
    }
  }

  /**
   * A path leaves out the extension its form adds.
   *
   * @param paths       the path each shape writes
   * @param interpreted what each shape is read as
   */
  @Require({MovedPartNamesPatch.class, Path.Finds.class, Interpreted.Finds.class})
  record NameLeavesOutExtension(
      @Require(Path.Finds.class) @NonNull Relation<Path> paths,
      @Require(Interpreted.Finds.class) @NonNull Relation<Interpreted> interpreted) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(paths.about(element)
          .flatMap(path -> interpreted.about(element).flatMap(read -> named(element, path, read))));
    }

    /**
     * Judges what a shape is named, against what it is read as.
     *
     * @param element the shape
     * @param path    the path it writes
     * @param read    what it is read as
     * @return the refusal, or empty when its name leaves out the extension
     */
    private static Optional<Reason.Declaration> named(Element element, Path path, Interpreted read) {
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
   * @param paths       the path each shape writes
   * @param interpreted what each shape is read as
   */
  @Require({MovedPartNamesPatch.class, Path.Finds.class, Interpreted.Finds.class})
  record ExtensionReadByForm(
      @Require(Path.Finds.class) @NonNull Relation<Path> paths,
      @Require(Interpreted.Finds.class) @NonNull Relation<Interpreted> interpreted) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(interpreted.about(element)
          .filter(read -> paths.about(element).isPresent())
          .flatMap(read -> element.annotation(Shaped.class)
              .flatMap(shaped -> shaped.string("extension"))
              .filter(strict -> !read.extensions().isEmpty() && !read.extensions().contains(strict))
              .map(strict -> Reason.Declaration.of(ExtensionReadByForm.class, element.display(),
                  "%1$s asks for .%2$s, but its form, %3$s, reads %4$s.", strict, read.as().name(),
                  listed(read.extensions()))
                  .withFix(new Fix.Help(String.format("Use one of those, or a form that reads .%s.", strict))))));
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
   * What the kinds here declare without a body, the runner answers for every
   * shape, so nothing a shape declares overrides it: a parameter, a need or a
   * default of the same name would answer in the runner's place.
   */
  record NotOverridden() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.is(Place.class) || type.outermost().isExactly(Shaped.class)) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(type.methods().stream()
          .flatMap(method -> method.overridden().stream()
              .filter(NotOverridden::answered)
              .findFirst()
              .map(answered -> Reason.Declaration.of(NotOverridden.class, method.display(),
                  "%s overrides %s, which the runner answers for every shape.", answered.display())
                  .withFix(new Fix.Help("Give it another name.")))
              .stream())
          .findFirst());
    }

    /**
     * Whether the runner answers a method: one a kind here declares without a
     * body.
     *
     * @param method the method
     * @return true when it does
     */
    private static boolean answered(Method method) {
      return method.declaring().outermost().isExactly(Shaped.class) && method.modifiers().contains(Modifier.ABSTRACT);
    }
  }

}
