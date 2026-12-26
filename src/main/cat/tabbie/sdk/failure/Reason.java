package cat.tabbie.sdk.failure;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.tree.Address;
import cat.tabbie.sdk.tree.Describe;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.tree.State;
import lombok.NonNull;

/**
 * Why work failed: what a tree, a plate or the registry would not do. A reason
 * is plain data, and the same reason may travel in either carrier: a
 * {@link Violation} when it is found while work describes its changes, and a
 * {@link Refusal} when it is found while work reads or carries them out. The
 * carrier says when; the reason says why. Callers that decide what to do next
 * switch over the reason, never over exception types.
 *
 * <p>
 * A moment saying no is {@link Declined}. Other reasons are grouped by what
 * they are about: a {@link Place place} in a tree,
 * a module's {@link Declaration declarations}, a {@link Change change} that
 * cannot be described, a shape's {@link Content content}, and the
 * {@link Registry registry} of what modules register.
 * Every reason states what went wrong as a sentence, and whether the same work
 * may succeed when it is tried again.
 */
public sealed interface Reason {

  /**
   * Describes the failure as a sentence.
   *
   * @return failure message
   */
  @NonNull
  String message();

  /**
   * Whether the same work may succeed when it is tried again, because what
   * failed it can pass, such as another lease releasing a path.
   *
   * @return true when retrying may succeed
   *
   * @apiNote false unless a reason says otherwise.
   */
  default boolean retryable() {
    return false;
  }

  /**
   * A moment said no: its {@code before} refusing what was asked, or dialogue
   * nobody could answer. Its message is the sentence the user sees.
   *
   * @param message the reason, as a sentence
   */
  record Declined(@NonNull String message) implements Reason {
  }

  /**
   * A place in a tree does not hold or allow what work asks of it.
   */
  sealed interface Place extends Reason {

    /**
     * Returns the address the work was at.
     *
     * @return address of the place
     */
    @NonNull
    Address address();

    /**
     * Nothing is at an address that work requires something at: nothing
     * exists there.
     *
     * @param address the first address on the way that holds nothing
     */
    record Missing(@NonNull Address address) implements Place {

      @Override
      public String message() {
        return String.format("Nothing is at %s.", address.shown());
      }
    }

    /**
     * Something is in the way of the work: something where a file is to be
     * created, something other than a file where one is to be read, replaced
     * or deleted, a file above the work's address, or a sibling whose name
     * differs from the work's only by case. What the work needed there follows
     * from the work.
     *
     * @param address address the work was at
     * @param at      address of what is in the way: the work's own, one above
     *                it, or a sibling
     * @param found   what is in the way
     */
    record Occupied(@NonNull Address address, @NonNull Address at, @NonNull State found) implements Place {

      /**
       * Checks that something was found.
       *
       * @throws IllegalArgumentException when nothing was found, which is
       *                                  {@link Missing}
       */
      public Occupied {
        if (found instanceof State.Absent) {
          throw new IllegalArgumentException("An occupied place holds something.");
        }
      }

      /**
       * Describes something in the way at the work's own address.
       *
       * @param address address the work was at
       * @param found   what is in the way there
       */
      public Occupied(@NonNull Address address, @NonNull State found) {
        this(address, address, found);
      }

      @Override
      public String message() {
        return at.equals(address)
            ? String.format("Found %s in the way at %s.", found.phrase(), address.shown())
            : String.format("Found %s at %s, in the way of %s.", found.phrase(), at.shown(), address.shown());
      }
    }

    /**
     * A permission work needs does not hold at a place, by the rules that
     * hold there.
     *
     * @param address    address of the work
     * @param permission permission it needs
     */
    record Denied(@NonNull Address address, @NonNull cat.tabbie.sdk.tree.Rule.Permission permission)
        implements Place {

      @Override
      public String message() {
        return String.format("%s is not %s.", address.shown(), permission.name().toLowerCase(Locale.ROOT));
      }
    }

    /**
     * The filesystem does not permit a write the tree allows.
     *
     * @param address address the work was at
     * @param at      the read-only file, or the directory that would hold it
     */
    record Unwritable(@NonNull Address address, @NonNull Address at) implements Place {

      @Override
      public String message() {
        return at.equals(address)
            ? String.format("The filesystem does not permit writing %s.", address.shown())
            : String.format("The filesystem does not permit writing %s in %s.", address.shown(), at.shown());
      }
    }

    /**
     * Another lease holds an address, on a plate that does not wait. It may
     * pass once that lease closes.
     *
     * @param address address the work was at
     */
    record Held(@NonNull Address address) implements Place {

      @Override
      public String message() {
        return String.format("Another lease holds %s.", address.shown());
      }

      @Override
      public boolean retryable() {
        return true;
      }
    }

    /**
     * An address does not lie in the directory work requires it in.
     *
     * @param address   address that lies elsewhere
     * @param directory directory it must lie in
     */
    record Outside(@NonNull Address address, @NonNull Address directory) implements Place {

      @Override
      public String message() {
        return String.format("%s does not lie in %s.", address.shown(), directory.shown());
      }
    }

    /**
     * An image found its place in another state than it was described from,
     * such as a file someone else edited since, so it changed nothing.
     *
     * @param address address of the image
     * @param found   the state the place was in
     */
    record Changed(@NonNull Address address, @NonNull State found) implements Place {

      @Override
      public String message() {
        return String.format("%s changed since it was described: it holds %s.", address.shown(), found.phrase());
      }
    }
  }

  /**
   * A declaration breaks one of the SDK's rules. The processor reports it
   * while a module compiles, and the registry refuses the module declaring
   * it with it when it loads modules, among the reasons
   * {@link cat.tabbie.sdk.registry.Registry#refused()} lists, with the same
   * message.
   *
   * <p>
   * A refusal says where, what is wrong, and how to put it right: the rule
   * refusing it, the declaration it names, the problem as a template with what
   * fills it, and its fixes, so a front end can show each part its own way.
   * Its message is the problem, then each fix's sentence. The refusals several
   * rules share are made by this type's factories, so they read alike.
   *
   * @param rule        the rule refusing it
   * @param declaration where: the type, method, component or argument
   *                    refused, by its name within the types enclosing it,
   *                    such as {@code Addon.Addons.Archives}
   * @param problem     what is wrong, as a template whose first {@code %s} is
   *                    the declaration
   * @param arguments   what fills the rest of the template, in order
   * @param fixes       how to put it right, in order
   */
  record Declaration(
      @NonNull Class<? extends Rule> rule,
      @NonNull String declaration,
      @NonNull String problem,
      @NonNull List<String> arguments,
      @NonNull List<Fix> fixes) implements Reason {

    /**
     * Copies what fills the problem and the fixes.
     */
    public Declaration {
      arguments = List.copyOf(arguments);
      fixes = List.copyOf(fixes);
    }

    /**
     * Refuses a declaration, with no fix yet.
     *
     * @param rule        the rule refusing it
     * @param declaration the declaration, by its name within the types
     *                    enclosing it
     * @param problem     what is wrong, as a template whose first {@code %s}
     *                    is the declaration
     * @param arguments   what fills the rest of the template, in order
     * @return the refusal
     */
    public static Declaration of(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String problem, @NonNull Object... arguments) {
      return new Declaration(rule, declaration, problem, Stream.of(arguments).map(String::valueOf).toList(),
          List.of());
    }

    /**
     * Refuses two markers together that say opposite things, such as
     * {@code @Tracked} and {@code @Untracked}.
     *
     * @param rule        the rule refusing it
     * @param declaration the declaration carrying them
     * @param first       the first marker, without its {@code @}
     * @param second      the second marker, without its {@code @}
     * @return the refusal
     */
    public static Declaration contradicting(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String first, @NonNull String second) {
      return of(rule, declaration, "%s has @%s and @%s.", first, second).withFix(new Fix.Help("Keep one."));
    }

    /**
     * Refuses a marker where it changes nothing.
     *
     * @param rule        the rule refusing it
     * @param declaration the declaration carrying it
     * @param marker      the marker, without its {@code @}
     * @param why         what decided it already, as a clause
     * @return the refusal
     */
    public static Declaration redundant(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String marker, @NonNull String why) {
      return of(rule, declaration, "%s has @%s, but %s, so it says nothing.", marker, why)
          .withFix(new Fix.Remove(String.format("@%s", marker)));
    }

    /**
     * Refuses a parameter, a record's field or a command's argument of a type
     * no parameter can be.
     *
     * @param rule        the rule refusing it
     * @param declaration the method, field or argument, within its type
     * @param type        its type
     * @return the refusal
     */
    public static Declaration unkeepable(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String type) {
      return of(rule, declaration, "%s's type, %s, isn't one a parameter can be.", type).withFix(new Fix.Help(
          "Use a string, a number, a boolean or an enum, a record of those, or a list of them."));
    }

    /**
     * Refuses a parameter kept in a file, or a field of one, of a type a file
     * can't keep as text, which keeps no lists.
     *
     * @param rule        the rule refusing it
     * @param declaration the method or field, within its type
     * @param type        its type
     * @return the refusal
     */
    public static Declaration unkeepableInFile(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String type) {
      return of(rule, declaration, "%s's type, %s, is one a file can't keep as text.", type).withFix(new Fix.Help(
          "Use a string, a number, a boolean or an enum, or a record of those."));
    }

    /**
     * Refuses a document Tabbie keeps, or a type declaring parameters, with no
     * registered type around it, so it has no key to be kept under.
     *
     * @param rule        the rule refusing it
     * @param declaration the document or type
     * @return the refusal
     */
    public static Declaration ownerless(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration) {
      return of(rule, declaration, """
          %s is kept by Tabbie, but neither it nor any type around it is registered, so it has no key to be \
          kept under.""").withFix(new Fix.Help("Declare it in a distribution."));
    }

    /**
     * Refuses a method carrying an annotation it doesn't fit.
     *
     * @param rule        the rule refusing it
     * @param declaration the method, within its type
     * @param annotation  the annotation, without its {@code @}
     * @param fit         what it is to fit it, as a clause after "so it"
     * @return the refusal
     */
    public static Declaration unfit(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String annotation, @NonNull String fit) {
      return of(rule, declaration, "%s has @%s, so it %s.", annotation, fit);
    }

    /**
     * Refuses an annotation where it doesn't belong.
     *
     * @param rule        the rule refusing it
     * @param declaration the method or type carrying it
     * @param annotation  the annotation, without its {@code @}
     * @param belongs     where it belongs
     * @return the refusal
     */
    public static Declaration displaced(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String annotation, @NonNull String belongs) {
      return of(rule, declaration, "%s has @%s, which belongs on %s.", annotation, belongs)
          .withFix(new Fix.Move(belongs));
    }

    /**
     * Refuses a type taking what an annotation says from the nearest type it
     * extends with it, when several are equally near.
     *
     * @param rule        the rule refusing it
     * @param declaration the type
     * @param annotation  the annotation, without its {@code @}
     * @param near        the types equally near it
     * @return the refusal
     */
    public static Declaration tied(@NonNull Class<? extends Rule> rule,
        @NonNull String declaration, @NonNull String annotation, @NonNull List<String> near) {
      return of(rule, declaration, "%s takes its @%s from the nearest type it extends, but %s are equally near.",
          annotation, String.join(" and ", near.stream().sorted().toList()))
          .withFix(new Fix.Help(String.format("Give it an @%s of its own.", annotation)));
    }

    /**
     * Returns this refusal with one more fix.
     *
     * @param fix the fix
     * @return a copy with the fix after the others
     */
    public Declaration withFix(@NonNull Fix fix) {
      return new Declaration(rule, declaration, problem, arguments,
          Stream.concat(fixes.stream(), Stream.of(fix)).toList());
    }

    @Override
    public String message() {
      String said = String.format(problem, Stream.concat(Stream.of(declaration), arguments.stream()).toArray());
      return Stream.concat(Stream.of(said), fixes.stream().map(Fix::sentence))
          .collect(Collectors.joining(" "));
    }

    /**
     * One way to put a refused declaration right, as data a front end can
     * show, or one day apply.
     */
    public sealed interface Fix {

      /**
       * Says the fix as a sentence.
       *
       * @return the sentence
       */
      @NonNull
      String sentence();

      /**
       * Writing an annotation on the declaration.
       *
       * @param annotation the annotation, as written, such as {@code @Shaped}
       * @param why        why, as a clause after it, or empty
       */
      record Add(@NonNull String annotation, @NonNull String why) implements Fix {

        @Override
        public String sentence() {
          return why.isEmpty() ? String.format("Add %s.", annotation) : String.format("Add %s %s.", annotation, why);
        }
      }

      /**
       * Removing an annotation from the declaration.
       *
       * @param annotation the annotation, as written, such as {@code @Tracked}
       */
      record Remove(@NonNull String annotation) implements Fix {

        @Override
        public String sentence() {
          return String.format("Remove %s.", annotation);
        }
      }

      /**
       * Writing something in place of what is refused.
       *
       * @param code what to write, such as {@code @Shaped("eula")}
       */
      record Write(@NonNull String code) implements Fix {

        @Override
        public String sentence() {
          return String.format("Write %s.", code);
        }
      }

      /**
       * Moving the declaration where it belongs, which the problem names.
       *
       * @param where where it belongs
       */
      record Move(@NonNull String where) implements Fix {

        @Override
        public String sentence() {
          return "Move it there.";
        }
      }

      /**
       * Any other way to put it right.
       *
       * @param sentence the way, as a sentence
       */
      record Help(@NonNull String sentence) implements Fix {
      }
    }
  }

  /**
   * A change cannot be described as requested, because it would be
   * malformed. An image that exists is never malformed: constructing,
   * composing, reducing and validating images fail with one of these instead
   * of producing one.
   */
  sealed interface Change extends Reason {

    /**
     * The change's before and after states are the same, so it changes
     * nothing. Both sides absent, equal content, and chunks that only hold
     * context are all unchanged.
     *
     * @param address file the change was on
     */
    record Unchanged(@NonNull Address address) implements Change {

      @Override
      public String message() {
        return String.format("A change of %s must change something.", address.shown());
      }
    }

    /**
     * The change names the root itself rather than a file beneath it.
     */
    record Root() implements Change {

      @Override
      public String message() {
        return "A changed file must lie beneath its root.";
      }
    }

    /**
     * A later change of a file does not continue from the state an earlier
     * change left it in, so the two cannot be applied one after the other.
     *
     * @param address file the changes were on
     */
    record Discontinuous(@NonNull Address address) implements Change {

      @Override
      public String message() {
        return String.format("Changes of %s must continue from one another.", address.shown());
      }
    }

    /**
     * Changes of different files were composed; only changes of one file
     * compose.
     *
     * @param first  file of the earlier change
     * @param second file of the later change
     */
    record Unrelated(@NonNull Address first, @NonNull Address second) implements Change {

      @Override
      public String message() {
        return String.format("Only changes of one file compose, not %s and %s.", first.shown(), second.shown());
      }
    }

    /**
     * Two images of one set change the same file, so the set cannot be
     * exposed in any order.
     *
     * @param address file both images change
     */
    record Clash(@NonNull Address address) implements Change {

      @Override
      public String message() {
        return String.format("A set may change %s only once.", address.shown());
      }
    }

    /**
     * One image of a set changes a file that another image's file lies
     * beneath, so the path would have to be both a file and a directory.
     *
     * @param directory changed file that another changed file lies beneath
     * @param file      changed file beneath it
     */
    record Nested(@NonNull Address directory, @NonNull Address file) implements Change {

      @Override
      public String message() {
        return String.format("%s cannot be a file while %s lies beneath it.", directory.shown(), file.shown());
      }
    }
  }

  /**
   * A shape's content is not what work reads it as: not in a form, broken, of
   * a version the form does not read, unsafe, too large, or not the bytes it
   * declares. Each names the shape it is about.
   */
  sealed interface Content extends Reason {

    /**
     * Returns the shape whose content failed.
     *
     * @return the shape
     */
    @NonNull
    Shape shape();

    /**
     * The shape is not in a form at all, such as bytes that are not JSON read
     * as JSON.
     *
     * @param shape the shape read
     * @param form  the form it was read as
     */
    record Unreadable(@NonNull Shape shape, @NonNull Class<? extends Form> form) implements Content {

      @Override
      public String message() {
        return String.format("%s cannot be read as %s.", shape.address().shown(), form.getSimpleName());
      }
    }

    /**
     * The shape is in a form, but broken: it lacks or contradicts what the form
     * requires.
     *
     * @param shape  the shape read
     * @param form   the form it was read as
     * @param detail what the form requires, as a sentence
     */
    record Malformed(@NonNull Shape shape, @NonNull Class<? extends Form> form, @NonNull String detail)
        implements Content {

      @Override
      public String message() {
        return String.format("%s is not a valid %s: %s", shape.address().shown(), form.getSimpleName(), detail);
      }
    }

    /**
     * The shape is in a form, but uses a version or feature the work cannot
     * read.
     *
     * @param shape  the shape read
     * @param form   the form it was read as
     * @param detail what is not supported, as a sentence
     */
    record Unsupported(@NonNull Shape shape, @NonNull Class<? extends Form> form, @NonNull String detail)
        implements Content {

      @Override
      public String message() {
        return String.format("%s uses what %s does not support here: %s", shape.address().shown(),
            form.getSimpleName(), detail);
      }
    }

    /**
     * An archive holds a path that is not safe to place, such as one leading
     * outside the archive or a name that is not portable.
     *
     * @param shape the archive
     * @param path  the path as the archive writes it
     */
    record Unsafe(@NonNull Shape shape, @NonNull String path) implements Content {

      @Override
      public String message() {
        return String.format("%s holds an unsafe path, %s.", shape.address().shown(), path);
      }
    }

    /**
     * The shape's content exceeds a limit, such as an archive's entry count.
     *
     * @param shape the shape read
     * @param limit the limit exceeded, as a sentence
     */
    record Exceeded(@NonNull Shape shape, @NonNull String limit) implements Content {

      @Override
      public String message() {
        return String.format("%s exceeds a limit: %s", shape.address().shown(), limit);
      }
    }

    /**
     * The bytes read from a file do not match what is declared of them: their
     * size, or a digest both know. It may pass when the bytes are read again,
     * such as from another origin.
     *
     * @param shape    the file read
     * @param expected what is declared of its bytes
     * @param found    what the bytes read are
     */
    record Mismatch(@NonNull Shape shape, @NonNull Describe expected, @NonNull Describe found) implements Content {

      @Override
      public String message() {
        return String.format("The bytes read from %s do not match what is declared of them.",
            shape.address().shown());
      }

      @Override
      public boolean retryable() {
        return true;
      }
    }
  }

  /**
   * What modules register cannot be read or settled.
   */
  sealed interface Registry extends Reason {

    /**
     * Something is registered twice: a type, a distribution's identifier, a
     * catalog, or a version within one.
     *
     * @param name what is registered twice
     */
    record Duplicate(@NonNull String name) implements Registry {

      @Override
      public String message() {
        return String.format("%s is registered twice.", name);
      }
    }

    /**
     * Something a module's registration lists cannot be reached: a type its
     * index names is not in the module, a catalog cannot be called, or an
     * annotation's elements cannot be read.
     *
     * @param name the type, method or element that cannot be reached
     */
    record Unreachable(@NonNull String name) implements Registry {

      @Override
      public String message() {
        return String.format("%s cannot be reached through its module's registration.", name);
      }
    }

    /**
     * A release is incomplete: no {@code @Install} shape of its distribution
     * applies to it, so core would have nowhere to put what it holds. The
     * registry finds it when it checks the release.
     *
     * @param release the release, by its canonical coordinates
     * @param type    the type of what it holds, by name
     */
    record Incomplete(@NonNull String release, @NonNull String type) implements Registry {

      @Override
      public String message() {
        return String.format("%s is incomplete: no @Install shape applying to it takes its %s.", release, type);
      }
    }
  }
}
