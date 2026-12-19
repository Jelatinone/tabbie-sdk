package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * Says the lock's files for a shape's owner go here: a distribution's build,
 * or each of a family's add-ons. Import reads them back by hash. How a file
 * goes in follows from the shape's kind: a File or Files shape takes a copy of
 * the file, named as {@code {name}} says, and a Folder or Folders shape unpacks
 * it into a folder of that name. The shape's form is read over what was laid
 * in, so content the form refuses fails the install before anything is
 * placed. On a distribution or family itself, which is the Cat's root, each
 * file unpacks over the root. Anywhere else it would install nothing, so it
 * is refused there, by its own rule beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Install.OnShapeOrRoot.class, Install.Installs.class})
public @interface Install {

  /**
   * It sits on a shape, or on a registered type itself, the Cat's root, since
   * files are installed nowhere else.
   */
  record OnShapeOrRoot() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.has(Install.class) && !type.is(Shaped.Kind.class) && !type.has(Registered.class)
          ? Optional.of(Reason.Declaration.displaced(OnShapeOrRoot.class, type.display(), "Install",
              "a shape or a registered type"))
          : Optional.empty();
    }
  }

  /**
   * Somewhere the lock's files go: a shape or registered type with
   * {@code @Install}, and whose files those are.
   *
   * @param about the type
   * @param owner the registered type it is, or is written in, nearest first
   */
  record Installed(@NonNull Type about, @NonNull Registered.Named owner) implements Fact {

    /**
     * Returns the regions its files are for.
     *
     * @return the regions its {@code @Applies}, and those around it, name
     */
    public Set<Applies.Region> regions() {
      return Applies.Region.read(about);
    }
  }

  /**
   * Gives each place files are installed. One with no registered type around
   * it has no owner, so nothing is installed there.
   *
   * @param named every registered type
   */
  @Require(OnShapeOrRoot.class)
  record Installs(@Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named)
      implements Rule.Compile<Installed> {

    @Override
    public Outcome<Installed> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return type.around().stream()
          .flatMap(each -> named.about(each).stream())
          .findFirst()
          .map(owner -> Outcome.of(new Installed(type, owner)))
          .orElseGet(Outcome::holds);
    }
  }
}
