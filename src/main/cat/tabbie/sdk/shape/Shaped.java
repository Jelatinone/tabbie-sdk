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
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Collar;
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
@Ruled(Shaped.Check.class)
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
  @Ruled(Shaped.Check.class)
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
  @Ruled(Shaped.Check.class)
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
  @Ruled(Shaped.Check.class)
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
  @Ruled(Shaped.Check.class)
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
   * The rules of a shape: marked where it redefines another, laid out with
   * plain names and a {@code %s} only where it means something, one per Collar
   * as its declaration says, named without the extension its form adds, and
   * reading a form or a Collar. It is under {@code @Shaped}, {@code @Collared}
   * and every kind of shape.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return Stream.of(marker(declaration).stream(), names(declaration), elements(declaration).stream())
          .flatMap(refusals -> refusals);
    }

    /**
     * Every redefinition says so with {@code @Shaped}, bare where it stays; a
     * bare {@code @Shaped} only on a redefinition; and one changing nothing
     * says nothing.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> marker(Declaration declaration) {
      String name = declaration.type().display();
      Optional<String> redefined = new Layout(declaration).redefines().stream()
          .findFirst()
          .map(each -> each.type().display());
      boolean bare = new Layout(declaration).marked() && new Layout(declaration).written().isEmpty();
      if (redefined.isPresent() && !new Layout(declaration).marked()) {
        return Optional.of(new Refusal.Unmarked(name, redefined.get()));
      }
      if (redefined.isEmpty() && bare && new Layout(declaration).kind().isPresent()) {
        return Optional.of(new Refusal.Stray(name));
      }
      if (redefined.isPresent() && bare && declaration.type().annotations().size() == 1
          && declaration.type().has(Shaped.class)
          && declaration.type().empty()) {
        return Optional.of(new Refusal.Same(name, redefined.get()));
      }
      return Optional.empty();
    }

    /**
     * A path of plain names, each {@code %s} where it means something, and the
     * form's extensions; and a collared shape names its own path.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> names(Declaration declaration) {
      if (new Layout(declaration).written().isEmpty()) {
        return new Layout(declaration).collared() && !declaration.metatabbie()
            ? Stream.of(new Refusal.Nameless(declaration.type().display(), "%s"))
            : Stream.empty();
      }
      return parts(declaration)
          .or(() -> unsaid(declaration))
          .map(Stream::of)
          .orElseGet(() -> Stream.concat(wildcards(declaration).stream(), extensions(declaration)));
    }

    /**
     * Each part one plain name, inside where the shape is declared, with no
     * {@code %} format but {@code %s}.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> parts(Declaration declaration) {
      String name = declaration.type().display();
      List<String> written = new Layout(declaration).written();
      String joined = String.join("/", written);
      Optional<String> odd = written.stream()
          .filter(part -> part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("...")
              || part.contains("/") || part.contains("\\"))
          .findFirst();
      if (odd.filter("..."::equals).isPresent()) {
        return Optional.of(new Refusal.Deep(name, joined));
      }
      if (odd.isPresent()) {
        return Optional.of(new Refusal.Escape(name, joined, odd.get()));
      }
      if (joined.replace("%s", "").contains("%")) {
        return Optional.of(new Refusal.Wild.Format(name, joined));
      }
      return Optional.empty();
    }

    /**
     * A Collar's part given a path of its own says {@code @Collared}, so its
     * {@code %s} reads as the Collar's name.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> unsaid(Declaration declaration) {
      return new Layout(declaration).redefines().stream()
          .findFirst()
          .filter(moved -> !new Layout(declaration).collared() && new Layout(declaration).oneEach())
          .map(moved -> new Refusal.Unsaid(declaration.type().display(), moved.type().display()));
    }

    /**
     * Each {@code %s} where it means something: one in the last part, two on a
     * collared list, the Collar's name on a collared node, and none in what is
     * one per Collar already.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> wildcards(Declaration declaration) {
      String name = declaration.type().display();
      List<String> written = new Layout(declaration).written();
      String joined = String.join("/", written);
      List<Layout.Segment> segments = new Layout(declaration).path().segments();
      long wildcards = segments.stream().mapToLong(Layout.Segment::wildcards).sum();
      Layout.Segment last = segments.getLast();
      boolean many = new Layout(declaration).many();
      if (new Layout(declaration).collared()) {
        long collars = segments.stream()
            .filter(each -> each.stands().filter(Layout.Stands.COLLAR::equals).isPresent())
            .count();
        Optional<Reason.Declaration> enclosed = new Layout(declaration).perCollarAround()
            .map(around -> enclosed(name, around));
        if (enclosed.isPresent()) {
          return enclosed;
        }
        if (many && (collars != 1 || last.wildcards() != 1 || wildcards != 2)) {
          List<String> example = written.size() > 1 ? written : List.of(last.text(), "%s");
          return Optional.of(new Refusal.Herd(name, new Layout(declaration).kind().orElseThrow().noun(),
              String.join(", ", example.stream().map(each -> String.format("\"%s\"", each)).toList())));
        }
        if (!many && wildcards != 1) {
          return Optional.of(new Refusal.Nameless(name, String.format("%%s_%s", last.text())));
        }
        return Optional.empty();
      }
      if (wildcards > 1) {
        return Optional.of(new Refusal.Wild.Many(name, joined));
      }
      if (wildcards == 1 && last.wildcards() == 0) {
        return Optional.of(new Refusal.Wild.Early(name, joined));
      }
      if (many && wildcards == 0) {
        return Optional.of(new Refusal.Tame(name, new Layout(declaration).kind().orElseThrow().shown(), joined));
      }
      return Optional.empty();
    }

    /**
     * A file named without the extension its form adds, and a strict extension
     * the form reads.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> extensions(Declaration declaration) {
      List<String> extensions = new Layout(declaration).extensions();
      Optional<Declaration.Type> form = new Layout(declaration).form();
      if (form.isEmpty() || extensions.isEmpty()) {
        return Stream.empty();
      }
      String name = declaration.type().display();
      String reads = form.get().name();
      String last = new Layout(declaration).written().getLast();
      Optional<Reason.Declaration> doubled = extensions.stream()
          .filter(extension -> last.endsWith(String.format(".%s", extension)))
          .findFirst()
          .map(extension -> {
            String stem = last.substring(0, last.length() - extension.length() - 1);
            String fix = extension.equals(extensions.getFirst())
                ? String.format("@Shaped(\"%s\")", stem)
                : String.format("@Shaped(value = \"%s\", extension = \"%s\")", stem, extension);
            return new Refusal.Doubled(name, last, reads, fix);
          });
      Optional<Reason.Declaration> foreign = new Layout(declaration).strict()
          .filter(strict -> !extensions.contains(strict))
          .map(strict -> new Refusal.Foreign(name, strict, reads, extensions));
      return Stream.concat(doubled.stream(), foreign.stream());
    }

    /**
     * What a shape reads is a form or a Collar; {@code Of<@Collared F>} only on
     * a list, outside what is one per Collar already; and a folder read as a
     * Collar says how it is one per Collar.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> elements(Declaration declaration) {
      String name = declaration.type().display();
      Optional<Declaration.Type> read = new Layout(declaration).reads().flatMap(Declaration.Use::type);
      if (read.isPresent() && !read.get().is(Form.class) && !read.get().is(Collar.class)) {
        return Optional.of(new Refusal.Unread(name, read.get().display()));
      }
      if (new Layout(declaration).eachCollared()) {
        return new Layout(declaration).many()
            ? new Layout(declaration).perCollarAround().map(around -> enclosed(name, around))
            : new Layout(declaration).kind().map(kind -> new Refusal.Single(name, kind.noun()));
      }
      return new Layout(declaration).form()
          .filter(form -> form.is(Collar.class) && new Layout(declaration).reads().isPresent()
              && !new Layout(declaration).collared()
              && new Layout(declaration).perCollarAround().isEmpty())
          .map(form -> new Refusal.Uncollared(name, form.name(), new Layout(declaration).many()));
    }

    /**
     * Refuses {@code @Collared} inside what is one per Collar already.
     *
     * @param name   the shape, as the refusal names it
     * @param around what it is inside that is one per Collar already
     * @return the refusal
     */
    private static Reason.Declaration enclosed(String name, Layout around) {
      return new Refusal.Enclosed(name, around.type().display(), around.collar());
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * A shape redefines another without saying so.
     *
     * @param declaration the redefining shape
     * @param redefined   the shape it redefines
     */
    record Unmarked(@NonNull String declaration, @NonNull String redefined) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s redefines %s. Add @Shaped so readers can see it: bare where it stays, with a path where it \
            moves.""", declaration, redefined);
      }
    }

    /**
     * A bare {@code @Shaped}, which marks a redefinition, on a shape that
     * redefines nothing.
     *
     * @param declaration the shape
     */
    record Stray(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s has @Shaped without a path, which marks a redefinition, but it redefines no shape. Give it a \
            path.""", declaration);
      }
    }

    /**
     * A redefinition that changes nothing.
     *
     * @param declaration the redefining shape
     * @param redefined   the shape it redefines
     */
    record Same(@NonNull String declaration, @NonNull String redefined) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s redefines %s but changes nothing about it, so it says nothing. Give it a path, tracking or an \
            install, or remove it.""", declaration, redefined);
      }
    }

    /**
     * A path part that leaves where the shape is declared, or is not one
     * plain name: empty, {@code .}, {@code ..}, or holding a separator.
     *
     * @param declaration the shape
     * @param path        its path, its parts joined by slashes
     * @param part        the part refused
     */
    record Escape(@NonNull String declaration, @NonNull String path, @NonNull String part) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s's path "%s" has "%s". A path stays inside where it's declared, so each part must be a plain \
            name.""", declaration, path, part);
      }
    }

    /**
     * {@code ...} for folders in between, which 1.0 does not support.
     *
     * @param declaration the shape
     * @param path        its path, its parts joined by slashes
     */
    record Deep(@NonNull String declaration, @NonNull String path) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s's path "%s" has "..." for folders in between, which 1.0 doesn't support. Declare each folder as \
            a shape and nest them.""", declaration, path);
      }
    }

    /**
     * A {@code %s} where it means nothing.
     */
    sealed interface Wild extends Refusal {

      /**
       * Returns the shape's path.
       *
       * @return its parts, joined by slashes
       */
      @NonNull
      String path();

      /**
       * A {@code %} format other than {@code %s}.
       *
       * @param declaration the shape
       * @param path        its path, its parts joined by slashes
       */
      record Format(@NonNull String declaration, @NonNull String path) implements Wild {

        @Override
        public String message() {
          return String.format("%s's path \"%s\" has a %% format other than %%s. Only %%s is allowed.", declaration,
              path);
        }
      }

      /**
       * More than one {@code %s}.
       *
       * @param declaration the shape
       * @param path        its path, its parts joined by slashes
       */
      record Many(@NonNull String declaration, @NonNull String path) implements Wild {

        @Override
        public String message() {
          return String.format("%s's path \"%s\" has more than one %%s. A shape takes one.", declaration, path);
        }
      }

      /**
       * A {@code %s} before the last part.
       *
       * @param declaration the shape
       * @param path        its path, its parts joined by slashes
       */
      record Early(@NonNull String declaration, @NonNull String path) implements Wild {

        @Override
        public String message() {
          return String.format("""
              %s has %%s before the last part of "%s". Only the last part takes %%s, so declare that folder as a \
              shape and nest this one in it.""", declaration, path);
        }
      }
    }

    /**
     * A shape holding many whose path has no {@code %s} to tell them apart.
     *
     * @param declaration the shape
     * @param kind        the kind it extends, such as {@code Shaped.Files}
     * @param path        its path, its parts joined by slashes
     */
    record Tame(@NonNull String declaration, @NonNull String kind, @NonNull String path) implements Refusal {

      @Override
      public String message() {
        return String.format("%s extends %s, so its path needs %%s in the last part, such as \"%s/%%s\".",
            declaration, kind, path);
      }
    }

    /**
     * {@code @Collared} on a list without its two {@code %s}: the Collar's
     * name before the last part, and each element's in it.
     *
     * @param declaration the shape
     * @param element     what each element is, {@code file} or
     *                    {@code folder}
     * @param example     a path it could have, its parts joined by
     *                    {@code ", "} in quotes
     */
    record Herd(@NonNull String declaration, @NonNull String element, @NonNull String example)
        implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s has @Collared on a list, so its path needs two %%s: the Collar's name in a folder before the last \
            part, and each %s's in the last, such as {%s}.""", declaration, element, example);
      }
    }

    /**
     * {@code @Collared} on one node with no {@code %s} for the Collar's
     * name, so every Collar's would be at the same path.
     *
     * @param declaration the shape
     * @param example     a path part it could have
     */
    record Nameless(@NonNull String declaration, @NonNull String example) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s has @Collared, so it needs its own @Shaped with one %%s for the Collar's name, such as "%s".""",
            declaration, example);
      }
    }

    /**
     * A Collar's part moved without {@code @Collared}, so its {@code %s}
     * would not read as the Collar's name.
     *
     * @param declaration the shape
     * @param redefined   the Collar's part it moves
     */
    record Unsaid(@NonNull String declaration, @NonNull String redefined) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s gives %s a path of its own, and %s is part of each Collar. Add @Collared, so %%s reads as the \
            Collar's name.""", declaration, redefined, redefined);
      }
    }

    /**
     * {@code @Collared} inside what is already one per Collar.
     *
     * @param declaration the shape
     * @param around      what it is laid out inside
     * @param collar      whether that is a Collar, rather than a collared shape
     */
    record Enclosed(@NonNull String declaration, @NonNull String around, boolean collar) implements Refusal {

      @Override
      public String message() {
        return String.format("%s is inside %s, which is %s, so it's already part of each Collar. Remove @Collared.",
            declaration, around, collar ? "a Collar" : "collared");
      }
    }

    /**
     * {@code Of<@Collared F>} on one file or folder, where {@code @Collared}
     * belongs on the shape.
     *
     * @param declaration the shape
     * @param node        what it is, {@code file} or {@code folder}
     */
    record Single(@NonNull String declaration, @NonNull String node) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s puts @Collared on the type it reads, but it's one %s. Put @Collared on the shape itself, with %%s \
            in its path for the Collar's name.""", declaration, node);
      }
    }

    /**
     * Folders read as a Collar without saying each is one per Collar.
     *
     * @param declaration the shape
     * @param collar      the Collar it reads
     * @param many        whether it holds many folders
     */
    record Uncollared(@NonNull String declaration, @NonNull String collar, boolean many) implements Refusal {

      @Override
      public String message() {
        return many
            ? String.format("""
                %s holds folders read as %s, a Collar, so each one is a Collar. Write \
                Shaped.Folders.Of<@Collared %s>.""", declaration, collar, collar)
            : String.format("""
                %s is a folder read as %s, a Collar, so it's a Collar's. Add @Collared, with %%s in its path for \
                the Collar's name.""", declaration, collar);
      }
    }

    /**
     * A file named with the extension its form adds itself.
     *
     * @param declaration the shape
     * @param file        the last part of its path, as written
     * @param form        the form it reads
     * @param fix         what to write instead
     */
    record Doubled(@NonNull String declaration, @NonNull String file, @NonNull String form, @NonNull String fix)
        implements Refusal {

      @Override
      public String message() {
        return String.format("%s names its file %s, but %s adds the extension itself. Write %s.", declaration, file,
            form, fix);
      }
    }

    /**
     * A strict extension the shape's form does not read.
     *
     * @param declaration the shape
     * @param extension   the extension asked for
     * @param form        the form it reads
     * @param reads       the extensions the form reads, in order
     */
    record Foreign(
        @NonNull String declaration,
        @NonNull String extension,
        @NonNull String form,
        @NonNull List<String> reads) implements Refusal {

      /**
       * Copies the extensions.
       */
      public Foreign {
        reads = List.copyOf(reads);
      }

      @Override
      public String message() {
        List<String> dotted = reads.stream().map(each -> String.format(".%s", each)).toList();
        String listed = dotted.size() == 1
            ? dotted.getFirst()
            : String.format("%s and %s", String.join(", ", dotted.subList(0, dotted.size() - 1)), dotted.getLast());
        return String.format("%s asks for .%s, but its form, %s, reads %s. Use one of those, or a form that reads .%s.",
            declaration, extension, form, listed, extension);
      }
    }

    /**
     * {@code Of<F>} where {@code F} is neither a form nor a Collar.
     *
     * @param declaration the shape
     * @param type        the type it reads
     */
    record Unread(@NonNull String declaration, @NonNull String type) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s reads %s, which is neither a form nor a Collar. Read a type extending Form, or one extending \
            Collar.""", declaration, type);
      }
    }
  }

}
