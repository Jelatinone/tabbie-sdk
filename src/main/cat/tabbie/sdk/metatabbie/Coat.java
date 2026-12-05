package cat.tabbie.sdk.metatabbie;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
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
  @Ruled(Coat.Outfit.Check.class)
  interface Outfit {

    /**
     * The rules of an outfit: a record in the distribution wearing it, of
     * Collar kinds, or an {@code Optional} or {@code List} of one, and one for
     * each side at most. It is under {@link Coat.Outfit} and every
     * distribution.
     */
    final class Check implements Rule {

      /**
       * Makes the rule, as {@link Rule} does, once, by this constructor.
       */
      public Check() {
      }

      @Override
      public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
        return outfits(declaration);
      }

      private static final Set<String> SIDES = Stream.of(Environment.values())
          .map(Environment::name)
          .collect(Collectors.toUnmodifiableSet());

      /**
       * An outfit is a record in the distribution wearing it, of Collar kinds,
       * or an {@code Optional} or {@code List} of one; and a distribution has
       * one outfit for each side at most.
       *
       * @param declaration the declaration
       * @return every refusal, empty when it passes
       */
      private static Stream<Reason.Declaration> outfits(Declaration declaration) {
        Stream<Reason.Declaration> own = Stream.empty();
        if (declaration.outfit()) {
          String name = declaration.type().display();
          boolean placed = declaration.type().record() && declaration.type().enclosing()
              .filter(each -> each.is(Distribution.class))
              .isPresent();
          own = placed
              ? declaration.type().components().stream()
                  .filter(component -> !worn(component.type()))
                  .map(component -> new Refusal.Unworn(String.format("%s.%s", name, component.name()),
                      component.type().type().map(Declaration.Type::name).orElse(component.type().qualified())))
              : Stream.of(new Refusal.Adrift(name));
        }
        List<Declaration> outfits = declaration.outfits();
        Stream<Reason.Declaration> twinned = outfits.stream()
            .flatMap(first -> outfits.subList(outfits.indexOf(first) + 1, outfits.size()).stream()
                .filter(second -> sides(first).stream().anyMatch(sides(second)::contains))
                .<Reason.Declaration>map(second -> new Refusal.Twinned(declaration.type().display(),
                    first.type().name(), second.type().name())))
            .limit(1);
        return Stream.concat(own, twinned);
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

      /**
       * Returns the sides an outfit applies to: those its {@code @Applies}
       * names, or every one.
       *
       * @param outfit the outfit
       * @return the sides' names
       */
      private static Set<String> sides(Declaration outfit) {
        return outfit.environments().isEmpty() ? SIDES : Set.copyOf(outfit.environments());
      }
    }

    /**
     * Why a declaration breaks these rules.
     */
    sealed interface Refusal extends Reason.Declaration {

      /**
       * An outfit's component that is not something a Cat wears.
       *
       * @param declaration the component, within its outfit
       * @param type        its type
       */
      record Unworn(@NonNull String declaration, @NonNull String type) implements Refusal {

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
      record Adrift(@NonNull String declaration) implements Refusal {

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
          implements Refusal {

        @Override
        public String message() {
          return String.format("""
              %s declares two outfits, %s and %s, that apply to one side. Give each side its own, with \
              @Applies(environments).""", declaration, first, second);
        }
      }
    }

  }
}
