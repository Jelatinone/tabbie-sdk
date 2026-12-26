package cat.tabbie.sdk.rule;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
import cat.tabbie.sdk.moment.At;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * What {@link Require @Require} may name, each one of its {@link #KINDS
 * kinds}: a {@link Rule}, which gives facts; a {@link Moment} or an {@link At},
 * which acts at a call; a {@link Document}, whose value a need takes; and a
 * {@link Shaped.Kind shape}, which a need takes itself. On a type, it names
 * types of the type's own kind among those {@link #ORDERED ordered}, so a rule
 * comes after rules, and a moment after moments.
 *
 * <p>
 * The kinds are a closed set, as a sealed type's would be. Its kinds are in
 * other packages, which a sealed type can't name where the SDK compiles its
 * own rules outside its module, so the set is listed here, and its own rule
 * refuses anything else extending it.
 */
@Ruled(Requirable.OneOfItsKinds.class)
public interface Requirable {

  /**
   * The kinds, each extending this one directly.
   */
  List<Class<? extends Requirable>> KINDS = List.of(
      // Give a fact
      Rule.class,

      // Act a call
      Moment.class,

      // Perform a call
      At.class,

      // Give a value
      Document.class,

      // Give itself
      Shaped.Kind.class);

  /**
   * The kinds that come after others, which {@code @Require} on a type orders:
   * a rule, interpreted after those it names, and a moment or an {@code At},
   * acting after those it names at the same call.
   */
  List<Class<? extends Requirable>> ORDERED = List.of(Rule.class, Moment.class, At.class);

  /**
   * Returns the kinds a type is.
   *
   * @param type the type
   * @return the kinds it extends, in the order of {@link #KINDS}, empty when
   *         it is none
   */
  static List<Class<? extends Requirable>> kinds(@NonNull Type type) {
    return KINDS.stream().filter(type::is).toList();
  }

  /**
   * Names kinds as a message does.
   *
   * @param kinds the kinds
   * @return such as {@code Moment}, or {@code Rule, Moment or At}, each named
   *         within the types it is written in, as {@code Shaped.Kind}
   */
  static String shown(@NonNull List<Class<? extends Requirable>> kinds) {
    List<String> names = kinds.stream()
        .map(kind -> kind.getCanonicalName().substring(kind.getPackageName().length() + 1))
        .toList();
    return names.size() < 2
        ? String.join("", names)
        : String.format("%s or %s", String.join(", ", names.subList(0, names.size() - 1)), names.getLast());
  }

  /**
   * Whatever extends this one is one of its kinds.
   */
  record OneOfItsKinds() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type type && !type.isExactly(Requirable.class) && kinds(type).isEmpty()
          ? Optional.of(Reason.Declaration.of(OneOfItsKinds.class, type.display(),
              "%s extends Requirable, but isn't a %s.", shown(KINDS))
              .withFix(new Fix.Help(String.format("Extend a %s instead.", shown(KINDS)))))
          : Optional.empty();
    }
  }
}
