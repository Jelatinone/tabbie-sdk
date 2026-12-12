package cat.tabbie.sdk.distribution;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.moment.Verb;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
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
 * The {@link Verb verbs}, such as {@link Start @Start}, are a distribution's
 * own: they sit only on a distribution, which declares each once, and one
 * holding its saving with {@link Hold @Hold} resumes it with
 * {@link Resume @Resume}. Being proxied, never instantiated, a distribution is
 * an interface. These rules are a distribution's, beside it here.
 */
@Ruled({Distribution.IsInterface.class, Distribution.EachVerbOnce.class, Distribution.HoldPairsWithResume.class})
public interface Distribution {

  /**
   * A distribution is an interface, never instantiated, since tabbie answers
   * for it.
   *
   * @param type the declared type
   */
  record IsInterface(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.interfaced()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(IsInterface.class, type.display(),
              "%s is a distribution, so it is an interface, never instantiated.")
              .withFix(new Fix.Help("Make it an interface.")));
    }
  }

  /**
   * A verb sits on a distribution. Every verb's mark names this rule, so it
   * runs wherever a verb is written.
   *
   * @param type   the declared type
   * @param method the verb's method
   * @param layout the type's layout
   */
  record VerbsOnDistribution(@NonNull Declaration.Type type, @NonNull Declaration.Method method,
      @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean distribution = layout.kind().isEmpty() && type.is(Distribution.class);
      return method.marked(Verb.class).stream()
          .filter(verb -> !distribution)
          .findFirst()
          .map(verb -> Reason.Declaration.displaced(VerbsOnDistribution.class, type.display(method),
              verb.display(), "a distribution"));
    }
  }

  /**
   * A distribution declares each verb once.
   *
   * @param type the declared type
   */
  record EachVerbOnce(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      Map<String, List<String>> verbs = new LinkedHashMap<>();
      type.methods().forEach(method -> method.marked(Verb.class)
          .forEach(verb -> verbs.computeIfAbsent(verb.display(), _ -> new ArrayList<>()).add(method.name())));
      return verbs.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> Reason.Declaration.of(EachVerbOnce.class, type.display(),
              "%s declares @%s twice, %s and %s.",
              entry.getKey(), entry.getValue().get(0), entry.getValue().get(1))
              .withFix(new Fix.Help("Keep one, and let an if inside it decide how.")));
    }
  }

  /**
   * A distribution holding its saving with {@code @Hold} resumes it with
   * {@code @Resume}, itself or through what it extends.
   *
   * @param type the declared type
   */
  record HoldPairsWithResume(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean holds = type.methods().stream().anyMatch(method -> method.has(Hold.class));
      return holds && !resumes(type)
          ? Optional.of(Reason.Declaration.of(HoldPairsWithResume.class, type.display(),
              "%s holds its saving with @Hold, but neither it nor what it extends declares @Resume.")
              .withFix(new Fix.Help("Add one that resumes it.")))
          : Optional.empty();
    }

    /**
     * Whether a type, or a type it extends, declares {@code @Resume}.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean resumes(Declaration.Type type) {
      return type.lineage().stream().anyMatch(each -> each.methods().stream().anyMatch(method -> method.has(
          Resume.class)));
    }
  }
}
