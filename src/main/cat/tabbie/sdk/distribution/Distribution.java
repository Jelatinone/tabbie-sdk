package cat.tabbie.sdk.distribution;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * A runtime family, such as the game as published, or a server loading add-ons,
 * declared as an interface that is never instantiated. It is the root of a
 * Cat: the {@link cat.tabbie.sdk.shape.Shaped shapes} nested in it are paths
 * from the Cat's folder, and its build goes where its
 * {@link cat.tabbie.sdk.moment.Install @Install} shape says. What content it
 * supports follows from each content family's install shapes, which the
 * {@link cat.tabbie.sdk.registry.Registry registry} reads. Version resolution,
 * installation conflicts, filesystem observations and deployment belong to
 * core.
 *
 * <p>
 * Every interface extending this one that a module {@link Registered registers}
 * is a distribution, named by its {@link Identity}: a mod loader is
 * {@code acme:modded}. What a distribution extends is what it is related to, so
 * the base every distribution of a game extends, such as {@code acme:base},
 * names all of them at once wherever {@link Applies} names distributions. Any
 * module can add distributions of its own, and the registry lists every
 * registered one.
 *
 * <p>
 * A distribution's environments are those of the nearest type-level
 * {@link Applies#environments()} up what it extends, or every environment when
 * none says. Its versions are read by the line the nearest {@link Catalog} up
 * what it extends names.
 *
 * <p>
 * How a Cat of it starts, stops, and holds its saving is said by an
 * {@link cat.tabbie.sdk.moment.At At} at each
 * {@link cat.tabbie.sdk.moment.Call call}, which may be declared anywhere,
 * such as nested in it, extending it:
 * {@code interface ServerStarting extends Java, At<Start>}. Being proxied,
 * never instantiated, a distribution is an interface. These rules are a
 * distribution's, beside it here.
 */
@Ruled({ Distribution.IsInterface.class, Distribution.GoesBy.class, Catalog.OneNearest.class,
    Applies.OneNearestEnvironments.class })
public interface Distribution {

  /**
   * Returns a distribution and the distributions it extends, level by level:
   * itself, then those it extends directly, then theirs, each once, nearest
   * first.
   *
   * @param type the distribution
   * @return the levels, itself alone first
   */
  static List<List<Type>> lineage(@NonNull Type type) {
    List<List<Type>> levels = new ArrayList<>();
    Set<Type> seen = new HashSet<>();
    List<Type> level = List.of(type);
    while (!level.isEmpty()) {
      levels.add(level);
      seen.addAll(level);
      level = level.stream()
          .flatMap(each -> each.supertypes().stream())
          .filter(each -> each.is(Distribution.class) && !seen.contains(each))
          .distinct()
          .toList();
    }
    return levels;
  }

  /**
   * Every name a distribution goes by: its own identifier and that of every
   * registered type it extends, as {@link Applies} names them.
   *
   * @param about the distribution
   * @param names the identifiers
   */
  record Names(@NonNull Type about, @NonNull Set<String> names) implements Fact {

    /**
     * Copies the names.
     */
    public Names {
      names = Set.copyOf(names);
    }
  }

  /**
   * Gives every name each distribution goes by. What it extends may be
   * another module's, so this waits until every module is loaded.
   *
   * @param named every registered type
   */
  record GoesBy(@Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named)
      implements Rule.Runtime<Names> {

    @Override
    public Outcome<Names> process(@NonNull Element element) {
      return element instanceof Type type
          ? Outcome.of(new Names(type, named.within(lineage(type).stream().flatMap(List::stream).toList()).stream()
              .map(each -> each.identity().canonical())
              .collect(Collectors.toSet())))
          : Outcome.holds();
    }
  }

  /**
   * A distribution is an interface, never instantiated, since tabbie answers
   * for it.
   */
  record IsInterface() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return (type instanceof Type.Interface || type instanceof Type.Annotation)
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.of(IsInterface.class, type.display(),
              "%s is a distribution, so it is an interface, never instantiated.")
              .withFix(new Fix.Help("Make it an interface.")));
    }
  }
}
