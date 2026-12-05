package cat.tabbie.sdk.failure;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.tree.Address;
import cat.tabbie.sdk.tree.Describe;
import cat.tabbie.sdk.tree.Rule;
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
   * A moment said no: a hook or a guard refusing what was asked, or dialogue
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
    record Denied(@NonNull Address address, @NonNull Rule.Permission permission) implements Place {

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
   * while a module compiles, and the registry throws a {@link Violation}
   * carrying it when it loads a module, so a module compiled without the
   * processor meets the same rules and messages. Each message names the
   * declaration within the types enclosing it, says what is wrong, then what
   * to write.
   */
  sealed interface Declaration extends Reason {

    /**
     * Returns the declaration refused.
     *
     * @return its name within the types enclosing it, such as
     *         {@code Plugin.Plugins.Jars}
     */
    @NonNull
    String declaration();

    /**
     * A shape redefines another without saying so.
     *
     * @param declaration the redefining shape
     * @param redefined   the shape it redefines
     */
    record Unmarked(@NonNull String declaration, @NonNull String redefined) implements Declaration {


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
    record Stray(@NonNull String declaration) implements Declaration {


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
    record Same(@NonNull String declaration, @NonNull String redefined) implements Declaration {


      @Override
      public String message() {
        return String.format("""
            %s redefines %s but changes nothing about it, so it says nothing. Give it a path, tracking or an \
            install, or remove it.""", declaration, redefined);
      }
    }

    /**
     * Two markers together that say opposite things, such as {@code @Tracked}
     * and {@code @Untracked}, or {@code @Home} and {@code @Collared}.
     *
     * @param declaration the declaration carrying them
     * @param first       the first marker, without its {@code @}
     * @param second      the second marker, without its {@code @}
     */
    record Torn(@NonNull String declaration, @NonNull String first, @NonNull String second) implements Declaration {

      @Override
      public String message() {
        return String.format("%s has @%s and @%s. Keep one.", declaration, first, second);
      }
    }

    /**
     * {@code @Tracked} or {@code @Untracked} where it changes nothing.
     *
     * @param declaration the shape
     * @param marker      the marker written, {@code Tracked} or
     *                    {@code Untracked}
     * @param why         what decided it already, as a clause
     */
    record Idle(@NonNull String declaration, @NonNull String marker, @NonNull String why) implements Declaration {


      @Override
      public String message() {
        return String.format("%s has @%s, but %s, so it says nothing. Remove @%s.", declaration, marker, why,
            marker);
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
    record Escape(@NonNull String declaration, @NonNull String path, @NonNull String part) implements Declaration {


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
    record Deep(@NonNull String declaration, @NonNull String path) implements Declaration {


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
    sealed interface Wild extends Declaration {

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
    record Tame(@NonNull String declaration, @NonNull String kind, @NonNull String path) implements Declaration {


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
        implements Declaration {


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
    record Nameless(@NonNull String declaration, @NonNull String example) implements Declaration {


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
    record Unsaid(@NonNull String declaration, @NonNull String redefined) implements Declaration {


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
    record Enclosed(@NonNull String declaration, @NonNull String around, boolean collar) implements Declaration {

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
    record Single(@NonNull String declaration, @NonNull String node) implements Declaration {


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
    record Uncollared(@NonNull String declaration, @NonNull String collar, boolean many) implements Declaration {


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
        implements Declaration {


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
        @NonNull List<String> reads) implements Declaration {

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
    record Unread(@NonNull String declaration, @NonNull String type) implements Declaration {


      @Override
      public String message() {
        return String.format("""
            %s reads %s, which is neither a form nor a Collar. Read a type extending Form, or one extending \
            Collar.""", declaration, type);
      }
    }

    /**
     * A file shape declaring parameters, though its form keeps no keys.
     *
     * @param declaration the shape
     * @param form        the form it reads, or empty when it reads none
     */
    record Keyless(@NonNull String declaration, @NonNull Optional<String> form) implements Declaration {

      @Override
      public String message() {
        return form
            .map(reads -> String.format("""
                %s declares parameters, but its form, %s, keeps no keys. Read the file as Properties.""",
                declaration, reads))
            .orElseGet(() -> String.format("""
                %s declares parameters, but reads no form. Make it a Shaped.File.Of<Properties>.""",
                declaration));
      }
    }

    /**
     * A parameter of a record type marking no field users set.
     *
     * @param declaration the method, within its type
     * @param record      the record type
     */
    record Unset(@NonNull String declaration, @NonNull String record) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s is a %s, but none of %s's fields carries @Parameter, so users set nothing in it. Mark the fields \
            users set with @Parameter.""", declaration, record, record);
      }
    }

    /**
     * A key named on a record's lone field users set, which is kept under its
     * parameter's key, so the key is never used.
     *
     * @param declaration the field, within its record
     * @param key         the key it names
     */
    record Moot(@NonNull String declaration, @NonNull String key) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s names the key %s, but it's its record's only field users set, so it's kept under its parameter's \
            key and %s is never used. Write @Parameter without a key.""", declaration, key, key);
      }
    }

    /**
     * Two parameters under one key: in one type and what it extends, in a
     * file together with a bundle's fields, or within one bundle.
     *
     * @param declaration the type or bundle
     * @param key         the key they share
     * @param first       the first under it
     * @param second      the second under it
     */
    record Repeated(@NonNull String declaration, @NonNull String key, @NonNull String first, @NonNull String second)
        implements Declaration {

      @Override
      public String message() {
        return String.format("%s keeps %s and %s under one key, %s. Give each its own key.", declaration, first,
            second, key);
      }
    }

    /**
     * A parameter, or a record's field, of a type no parameter can be: a
     * string, a number, a boolean or an enum, a record of those, or, outside
     * a file, a list of them.
     *
     * @param declaration the method or field, within its type
     * @param type        its type
     * @param filed       whether it is kept in a file, which keeps no lists
     */
    record Unworded(@NonNull String declaration, @NonNull String type, boolean filed) implements Declaration {

      @Override
      public String message() {
        return filed
            ? String.format("""
                %s's type, %s, is one a file can't keep as text. Use a string, a number, a boolean or an enum, or a \
                record of those.""", declaration, type)
            : String.format("""
                %s's type, %s, isn't one a parameter can be. Use a string, a number, a boolean or an enum, a \
                record of those, or a list of them.""", declaration, type);
      }
    }

    /**
     * A parameter with no default: an abstract method, with no body to give
     * one.
     *
     * @param declaration the method, within its type
     */
    record Defaultless(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s is a parameter with no default. Make it a default method whose body returns the default.""",
            declaration);
      }
    }

    /**
     * A record Tabbie keeps, or a type declaring parameters, with no
     * registered type around it, or itself registered, so it has no key to be
     * kept under.
     *
     * @param declaration the record or type
     */
    record Ownerless(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s is kept by Tabbie, but neither it nor any type around it is registered, so it has no key to be \
            kept under. Declare it in a distribution.""", declaration);
      }
    }

    /**
     * A type declaring parameters set aside in the Bed, though a Cat's
     * parameters travel with it.
     *
     * @param declaration the type
     */
    record Aside(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s declares parameters, so it can't be @Untracked: a Cat's parameters travel with it, not with its \
            Bed. Remove @Untracked.""", declaration);
      }
    }

    /**
     * An outfit's component that is not something a Cat wears.
     *
     * @param declaration the component, within its outfit
     * @param type        its type
     */
    record Unworn(@NonNull String declaration, @NonNull String type) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s's type, %s, isn't something a Cat wears. Wear a Collar kind, or an Optional or List of one.""",
            declaration, type);
      }
    }

    /**
     * An outfit that is not a record declared in a distribution.
     *
     * @param declaration the outfit
     */
    record Adrift(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s is a Coat.Outfit, so it's a record declared in the distribution that wears it.""", declaration);
      }
    }

    /**
     * Two outfits a distribution declares for one side.
     *
     * @param declaration the distribution
     * @param first       the first outfit
     * @param second      the second outfit
     */
    record Twinned(@NonNull String declaration, @NonNull String first, @NonNull String second)
        implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s declares two outfits, %s and %s, that apply to one side. Give each side its own, with \
            @Applies(environments).""", declaration, first, second);
      }
    }

    /**
     * {@code @Applies(to)} naming a distribution no module registers, so it
     * would never apply. Only the registry, which sees every module, finds
     * it.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param distribution the identifier it names
     */
    record Unknown(@NonNull String declaration, @NonNull String distribution) implements Declaration {


      @Override
      public String message() {
        return String.format("""
            %s applies to %s, which no module registers. Name a registered distribution, or register one by that \
            identifier.""", declaration, distribution);
      }
    }

    /**
     * A method carrying an annotation it doesn't fit, such as a parameter
     * that takes something.
     *
     * @param declaration the method, within its type
     * @param annotation  the annotation, without its {@code @}
     * @param fit         what it is to fit it, as a clause after "so it"
     */
    record Unfit(@NonNull String declaration, @NonNull String annotation, @NonNull String fit)
        implements Declaration {

      @Override
      public String message() {
        return String.format("%s has @%s, so it %s.", declaration, annotation, fit);
      }
    }

    /**
     * An annotation where it doesn't belong, such as a parameter on a type
     * that keeps none.
     *
     * @param declaration the method or type carrying it
     * @param annotation  the annotation, without its {@code @}
     * @param belongs     where it belongs
     */
    record Displaced(@NonNull String declaration, @NonNull String annotation, @NonNull String belongs)
        implements Declaration {

      @Override
      public String message() {
        return String.format("%s has @%s, which belongs on %s. Move it there.", declaration, annotation, belongs);
      }
    }

    /**
     * Bounds on a parameter, or a bundle's field, that isn't a number.
     *
     * @param declaration the method or field, within its type
     * @param type        its type
     */
    record Unmeasured(@NonNull String declaration, @NonNull String type) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s names a min or a max, but its type, %s, isn't a number. Bound only numbers, or remove the \
            bounds.""", declaration, type);
      }
    }

    /**
     * Bounds that run backwards: a min above the max.
     *
     * @param declaration the method or field, within its type
     * @param bounds      its bounds, as written
     */
    record Reversed(@NonNull String declaration, @NonNull String bounds) implements Declaration {

      @Override
      public String message() {
        return String.format("%s's bounds, %s, run backwards. Swap its min and max.", declaration, bounds);
      }
    }

    /**
     * An override of a parameter that writes {@code @Parameter} again, though
     * it takes its key and bounds from the original.
     *
     * @param declaration the override, within its type
     * @param key         the original's key
     */
    record Restated(@NonNull String declaration, @NonNull String key) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s overrides the parameter %s, so it takes its key and bounds from there. Remove @Parameter, and \
            change only the default.""", declaration, key);
      }
    }

    /**
     * A parameter, or a bundle's field, whose default lies outside its
     * bounds. Only the registry finds it, since it calls the default.
     *
     * @param declaration the method or field, within its type
     * @param value       the default, as text
     * @param bounds      its bounds, as written
     */
    record Outbound(@NonNull String declaration, @NonNull String value, @NonNull String bounds)
        implements Declaration {

      @Override
      public String message() {
        return String.format("%s defaults to %s, outside its bounds, %s. Give it a default within them.",
            declaration, value, bounds);
      }
    }

    /**
     * One verb declared twice in one distribution, though a distribution has
     * one way each to start, stop, hold and resume.
     *
     * @param declaration the distribution
     * @param verb        the verb, without its {@code @}
     * @param first       the first method declaring it
     * @param second      the second method declaring it
     */
    record Rival(@NonNull String declaration, @NonNull String verb, @NonNull String first, @NonNull String second)
        implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s declares @%s twice, %s and %s. Keep one, and let an if inside it decide how.""", declaration, verb,
            first, second);
      }
    }

    /**
     * A distribution that holds its saving with nothing to resume it.
     *
     * @param declaration the distribution
     */
    record Unresumed(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s holds its saving with @Hold, but neither it nor what it extends declares @Resume. Add one that \
            resumes it.""", declaration);
      }
    }

    /**
     * A moment taking an argument Tabbie can't hand over.
     *
     * @param declaration the moment, within its type
     * @param type        the argument's type
     */
    record Unbound(@NonNull String declaration, @NonNull String type) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s takes a %s, which Tabbie can't hand over. Take a shape, an outfit, a record the code keeps, as a \
            Metatabbie.Document or an Optional, and read parameters through this or a handle.""", declaration,
            type);
      }
    }

    /**
     * A change method watching a key no parameter of its type, or of what it
     * extends, has.
     *
     * @param declaration the change method, within its type
     * @param key         the key it names
     */
    record Unmatched(@NonNull String declaration, @NonNull String key) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s watches the parameter %s, but nothing here or in what it extends declares one by that key. Name a \
            parameter's key.""", declaration, key);
      }
    }

    /**
     * A moment reaching a shape or record outside its scope: its own type's,
     * and those of what its type extends.
     *
     * @param declaration the moment, within its type
     * @param reads       the shape or record it reaches
     * @param owner       the type that one belongs to
     */
    record Snoop(@NonNull String declaration, @NonNull String reads, @NonNull String owner) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s reads %s, which belongs to %s. A moment sees its own type's shapes and records, and those of what \
            it extends. Extend %s, or remove it.""", declaration, reads, owner, owner);
      }
    }

    /**
     * Two parameters of one record type with commands in one type, so a
     * command on the record couldn't say which it changes.
     *
     * @param declaration the type
     * @param bundle      the record type
     * @param first       the first parameter
     * @param second      the second parameter
     */
    record Paired(@NonNull String declaration, @NonNull String bundle, @NonNull String first, @NonNull String second)
        implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s declares two parameters of %s, %s and %s, so a command on %s couldn't tell which it changes. Give \
            each its own record type.""", declaration, bundle, first, second, bundle);
      }
    }

    /**
     * An override of a guard, though a guard binds every type extending its
     * own.
     *
     * @param declaration the override, within its type
     * @param guard       the guard it overrides, within its type
     */
    record Overridden(@NonNull String declaration, @NonNull String guard) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s overrides the guard %s, but a guard binds every type extending its own. Remove the override, and \
            change what it guards with a hook.""", declaration, guard);
      }
    }

    /**
     * A hook on a record that isn't public, so Tabbie can't call it.
     *
     * @param declaration the hook, within its type
     * @param hook        the hook's annotation, without its {@code @}
     */
    record Shy(@NonNull String declaration, @NonNull String hook) implements Declaration {

      @Override
      public String message() {
        return String.format("%s has @%s, but isn't public, so Tabbie can't call it. Make it public.", declaration,
            hook);
      }
    }

    /**
     * A guard with no Javadoc, though its Javadoc is what Tabbie says when it
     * refuses.
     *
     * @param declaration the guard, within its type
     */
    record Unstated(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s is a guard, but has no Javadoc, which is what Tabbie says when it refuses. Write the promise it \
            keeps as its Javadoc.""", declaration);
      }
    }

    /**
     * A bound in {@code @Applies} that the line it is read in can't read as
     * one of its versions.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param bound       the bound as written
     * @param element     the element it is written in, {@code since} or
     *                    {@code before}
     * @param line        the version type reading it, by simple name
     * @param why         what the line says is wrong, as a sentence
     */
    record Fuzzy(
        @NonNull String declaration,
        @NonNull String bound,
        @NonNull String element,
        @NonNull String line,
        @NonNull String why) implements Declaration {

      @Override
      public String message() {
        return String.format("%s's @Applies(%s = \"%s\") isn't a version %s reads: %s", declaration, element, bound,
            line, why);
      }
    }

    /**
     * Bounds in {@code @Applies} whose {@code since} doesn't come before their
     * {@code before}, so the region applies to no version.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param since       the first bound, as written
     * @param before      the second bound, as written
     */
    record Hollow(@NonNull String declaration, @NonNull String since, @NonNull String before)
        implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s's @Applies(since = "%s", before = "%s") applies to no version, since %s doesn't come before %s. \
            Swap them, or widen the range.""", declaration, since, before, since, before);
      }
    }

    /**
     * Bounds in {@code @Applies} with no {@code @Catalog} on the declaration
     * or around it naming the line they are read in.
     *
     * @param declaration the declaration carrying {@code @Applies}
     */
    record Uncatalogued(@NonNull String declaration) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s's @Applies bounds versions, but nothing names the line they're read in. Add @Catalog with the \
            line's version type to it, or to a type around it.""", declaration);
      }
    }

    /**
     * A {@code @Catalog} naming a type that can't read and order versions: one
     * that isn't a {@link cat.tabbie.sdk.target.Version} of itself, or has no
     * public constructor taking a version's id.
     *
     * @param declaration the type carrying {@code @Catalog}
     * @param line        the type it names
     */
    record Unordered(@NonNull String declaration, @NonNull String line) implements Declaration {

      @Override
      public String message() {
        return String.format("""
            %s's @Catalog names %s, which can't read and order versions. Make it implement Version<%s>, with a \
            public constructor taking the version's id.""", declaration, line, line);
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
        return String.format("A change of %s must change something.", address.canonical());
      }
    }

    /**
     * The change names the root itself rather than a file beneath it.
     *
     * @param address the root's address the change named
     */
    record Root(@NonNull Address address) implements Change {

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
        return String.format("Changes of %s must continue from one another.", address.canonical());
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
        return String.format("Only changes of one file compose, not %s and %s.", first.canonical(), second.canonical());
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
        return String.format("A set may change %s only once.", address.canonical());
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
        return String.format("%s cannot be a file while %s lies beneath it.", directory.canonical(), file.canonical());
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
     * Something is named that no kind or registration covers, such as a
     * registered type that is neither a distribution nor a content family.
     *
     * @param name what is named
     */
    record Unregistered(@NonNull String name) implements Registry {

      @Override
      public String message() {
        return String.format("No kind or registration covers %s.", name);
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

    /**
     * A region bounds versions in one line, but distributions it names read
     * their versions in another, so its bounds can't be compared with theirs.
     *
     * @param region        the declaration the region belongs to
     * @param line          the version type its bounds are read in, by simple
     *                      name
     * @param distributions the distributions it names reading another line, by
     *                      identifier
     */
    record Unaligned(@NonNull String region, @NonNull String line, @NonNull Set<String> distributions)
        implements Registry {

      /**
       * Copies the distributions.
       */
      public Unaligned {
        distributions = Set.copyOf(distributions);
      }

      @Override
      public String message() {
        return String.format("""
            %s bounds versions in %s, but %s read theirs in another line. Give each line its own \
            declaration.""", region, line, distributions.stream().sorted().collect(Collectors.joining(", ")));
      }
    }
  }
}
