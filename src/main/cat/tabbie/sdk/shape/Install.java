package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Version;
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
 * is refused there, by its own rule beside it here. Its files are for
 * wherever it applies, as {@link Applies.Under} reads, and where its owner's
 * files can go is where each it owns applies, as {@link Reach} says.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Install.OnShapeOrRoot.class, Install.Installs.class, Applies.ReadsUnder.class})
public @interface Install {

  /**
   * It sits on a shape, or on a registered type itself, the Cat's root, since
   * files are installed nowhere else.
   */
  record OnShapeOrRoot() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return type.has(Install.class) && !type.is(Shaped.Place.class) && !type.has(Registered.class)
          ? Outcome.refused(Reason.Declaration.displaced(OnShapeOrRoot.class, type.display(), "Install",
              "a shape or a registered type"))
          : Outcome.holds();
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
      return named.within(type.around()).findFirst()
          .map(owner -> Outcome.of(new Installed(type, owner)))
          .orElseGet(Outcome::holds);
    }
  }

  /**
   * Where a registered type's files can go: wherever each {@code @Install}
   * shape it owns applies, or each one a registered type it extends owns, as
   * {@link Applies.Under} reads it. A family's content is compatible only
   * where it reaches, and a distribution's build is complete only where it
   * does.
   *
   * @param about  the registered type
   * @param scopes where its files can go, at least one
   */
  record Reach(@NonNull Type about, @NonNull Set<Applies.Scope> scopes) implements Fact {

    /**
     * Copies the scopes.
     */
    public Reach {
      scopes = Set.copyOf(scopes);
    }

    /**
     * Whether the type's files can go to a distribution, at a version, in an
     * environment.
     *
     * @param distribution the registered distribution
     * @param version      a version of the line it reads
     * @param environment  the environment
     * @return true when a shape it owns applies there
     */
    public boolean appliesTo(
        @NonNull Type distribution,
        @NonNull Version<?> version,
        @NonNull Environment environment) {
      return scopes.stream().anyMatch(scope -> scope.appliesTo(distribution, version, environment));
    }
  }

  /**
   * Gives where each registered type's files can go, once it owns a place
   * files are installed. Where those apply may follow another module's
   * types, so this waits until every module is loaded.
   *
   * @param installs each place files are installed
   * @param unders   where each type applies
   */
  record Reaches(
      @Require(Installs.class) @NonNull Relation<Installed> installs,
      @Require(Applies.ReadsUnder.class) @NonNull Relation<Applies.Under> unders) implements Rule.Runtime<Reach> {

    @Override
    public Outcome<Reach> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      Set<Applies.Scope> scopes = installs.stream()
          .filter(installed -> type.is(installed.owner().about()))
          .flatMap(installed -> unders.about(installed.about()).stream())
          .flatMap(under -> under.scopes().stream())
          .collect(Collectors.toSet());
      return scopes.isEmpty() ? Outcome.holds() : Outcome.of(new Reach(type, scopes));
    }
  }
}
