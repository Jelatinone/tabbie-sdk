package cat.tabbie.sdk.metatabbie;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Environment;
import lombok.NonNull;

/**
 * What a Cat wears that carries settings. The root Coat is a distribution's
 * own: the {@link Parameter parameters} it and its shapes declare. A
 * {@link Collar} is a Coat that also holds a save. A distribution says what
 * it wears besides its own settings with an {@link Outfit}.
 */
public interface Coat {

  /**
   * What a distribution wears besides its own settings, as a record declared
   * in the distribution. Each component's name is its key, and its type is a
   * Collar kind, or an {@code Optional} or {@code List} of one, saying how
   * many it wears. The first component is the main one. A distribution whose
   * sides wear differently declares one for each, with
   * {@code @Applies(environments)}, and a distribution declaring none wears
   * what the nearest distribution it extends wears.
   */
  @Ruled({Coat.Outfit.DeclaredInDistribution.class, Coat.Outfit.ComponentsAreWorn.class})
  interface Outfit {

    /**
     * An outfit is a record declared in the distribution wearing it.
     *
     * @param type the declared type
     */
    record DeclaredInDistribution(@NonNull Declaration.Type type) implements Rule {

      @Override
      public Optional<Reason.Declaration> refusal() {
        // The SDK compiles under these rules too, and Coat.Outfit itself is no outfit
        boolean outfit = type.is(Coat.Outfit.class) && !type.isExactly(Coat.Outfit.class);
        boolean placed = type.record() && type.enclosing().filter(each -> each.is(Distribution.class)).isPresent();
        return outfit && !placed
            ? Optional.of(Reason.Declaration.of(DeclaredInDistribution.class, type.display(),
                "%s is a Coat.Outfit, so it's a record declared in the distribution that wears it."))
            : Optional.empty();
      }
    }

    /**
     * Each component of an outfit is something a Cat wears: a Collar kind, or
     * an {@code Optional} or {@code List} of one.
     *
     * @param type      the outfit
     * @param component one of its components
     */
    @Rule.After(DeclaredInDistribution.class)
    record ComponentsAreWorn(@NonNull Declaration.Type type, @NonNull Declaration.Component component) implements Rule {

      @Override
      public Optional<Reason.Declaration> refusal() {
        return worn(component.type())
            ? Optional.empty()
            : Optional.of(Reason.Declaration.of(ComponentsAreWorn.class, type.display(component),
                "%s's type, %s, isn't something a Cat wears.", component.type().type()
                    .map(Declaration.Type::name).orElse(component.type().qualified()))
                .withFix(new Fix.Help("Wear a Collar kind, or an Optional or List of one.")));
      }

      /**
       * Whether a type is something a Cat wears: a Collar kind, or an
       * {@code Optional} or {@code List} of one.
       *
       * @param type the type, as written
       * @return true when it is
       */
      private static boolean worn(Declaration.Use type) {
        if (type.is(Optional.class) || type.is(List.class)) {
          return type.arguments().size() == 1 && worn(type.arguments().getFirst());
        }
        return type.type().filter(each -> each.is(Collar.class)).isPresent();
      }
    }

    /**
     * A distribution declares one outfit for each side at most.
     *
     * @param type the distribution
     */
    record OnePerSide(@NonNull Declaration.Type type) implements Rule {

      /**
       * Every side, by name: what an outfit naming none applies to.
       */
      private static final Set<String> SIDES = Stream.of(Environment.values())
          .map(Environment::name)
          .collect(Collectors.toUnmodifiableSet());

      @Override
      public Optional<Reason.Declaration> refusal() {
        List<Declaration.Type> outfits = type.nested().stream()
            .filter(each -> each.is(Coat.Outfit.class))
            .sorted(Comparator.comparing(Declaration.Type::name))
            .toList();
        return outfits.stream()
            .flatMap(first -> outfits.subList(outfits.indexOf(first) + 1, outfits.size()).stream()
                .filter(second -> sides(first).stream().anyMatch(sides(second)::contains))
                .map(second -> Reason.Declaration.of(OnePerSide.class, type.display(),
                    "%s declares two outfits, %s and %s, that apply to one side.", first.name(), second.name())
                    .withFix(new Fix.Help("Give each side its own, with @Applies(environments)."))))
            .findFirst();
      }

      /**
       * Returns the sides an outfit applies to: those its {@code @Applies}
       * names, or every one.
       *
       * @param outfit the outfit
       * @return the sides' names
       */
      private static Set<String> sides(Declaration.Type outfit) {
        List<String> written = outfit.annotation(Applies.class)
            .map(each -> each.strings("environments"))
            .orElse(List.of());
        return written.isEmpty() ? SIDES : Set.copyOf(written);
      }
    }

  }
}
