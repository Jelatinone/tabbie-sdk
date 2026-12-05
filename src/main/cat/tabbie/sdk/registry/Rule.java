package cat.tabbie.sdk.registry;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import lombok.NonNull;

/**
 * The rules of one annotation or type, checked by the processor while a
 * module compiles and by the registry when it loads one, so both refuse the
 * same declarations with the same {@link Reason.Declaration reasons}.
 *
 * <p>
 * A rule lives in its own file beside what it rules, which names it with
 * {@link Ruled}, and holds its own refusals: a shape's beside
 * {@code @Shaped}, a parameter's beside {@code @Parameter}, a moment's beside
 * {@code @Verb} and {@code @Hook}, a record's beside {@code Metatabbie}, an
 * outfit's beside {@code Coat.Outfit}, and so on. A declaration is under the
 * rules named on the annotations written on it, its methods, and every type
 * it extends, on those annotations' own annotations, and on the types it
 * extends themselves. {@link #checkAll} and {@link #loadAll} find them and
 * run each once.
 *
 * <p>
 * A rule is a top-level class with a public constructor taking nothing. It
 * answers on its own: it reads the declaration, and refuses what breaks it,
 * each refusal naming the declaration, saying what is wrong, then what to
 * write. A declaration's refusals are every rule's together.
 */
public interface Rule {

  /**
   * Each rule made once, by its class's name, or empty when no class by that
   * name can be loaded here, as a module's own rule can't while the module
   * compiles.
   */
  Map<String, Optional<Rule>> MADE = new ConcurrentHashMap<>();

  /**
   * Checks a declaration as written.
   *
   * @param declaration the declaration
   * @return every refusal, empty when it passes
   */
  Stream<Reason.Declaration> check(@NonNull Declaration declaration);

  /**
   * Checks a declaration against what the registry knows once it has read
   * every module: the distributions, and the line each reads. Only the
   * registry calls it, so a rule checks here what needs the modules loaded.
   *
   * @param type        the declared type, as loaded
   * @param declaration the declaration
   * @param registry    the registry, read
   * @return every refusal, empty when it passes
   * @throws cat.tabbie.sdk.failure.Violation with
   *                                          {@link Reason.Registry.Unreachable}
   *                                          when something the check calls
   *                                          can't be called
   */
  default Stream<Reason> load(@NonNull Class<?> type, @NonNull Declaration declaration, @NonNull Registry registry) {
    return Stream.empty();
  }

  /**
   * Checks a declaration as written by every rule it is under, as the
   * processor does while a module compiles and the registry when it loads
   * one.
   *
   * @param declaration the declaration
   * @return every refusal, empty when it passes
   */
  static List<Reason.Declaration> checkAll(@NonNull Declaration declaration) {
    return ruling(declaration.type()).stream()
        .map(Rule::made)
        .flatMap(Optional::stream)
        .flatMap(rule -> rule.check(declaration))
        .toList();
  }

  /**
   * Checks a declaration, as the registry loads it, by every rule it is
   * under, against what the registry knows.
   *
   * @param type        the declared type, as loaded
   * @param declaration the declaration
   * @param registry    the registry, read
   * @return every refusal, empty when it passes
   */
  static List<Reason> loadAll(@NonNull Class<?> type, @NonNull Declaration declaration,
      @NonNull Registry registry) {
    return ruling(declaration.type()).stream()
        .map(Rule::made)
        .flatMap(Optional::stream)
        .flatMap(rule -> rule.load(type, declaration, registry))
        .toList();
  }

  /**
   * Names the rules a type is under: those named on it and every type it
   * extends, and on the annotations written on any of them or their methods,
   * and on those annotations' own annotations.
   *
   * @param type the type
   * @return the rules' class names, in the order they are found
   */
  private static Set<String> ruling(Declaration.Type type) {
    Set<String> rules = new LinkedHashSet<>();
    Deque<Declaration.Type> pending = new ArrayDeque<>(List.of(type));
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Declaration.Type each = pending.removeFirst();
      if (!seen.add(each.qualified())) {
        continue;
      }
      named(each).ifPresent(rules::add);
      Stream.concat(Stream.<Declaration.Element>of(each), each.methods().stream())
          .flatMap(element -> element.annotated().stream())
          .forEach(annotation -> {
            named(annotation).ifPresent(rules::add);
            annotation.marked(Ruled.class).forEach(meta -> named(meta).ifPresent(rules::add));
          });
      pending.addAll(each.supertypes());
    }
    return rules;
  }

  /**
   * Names the rule a type or annotation carries.
   *
   * @param type the type or annotation, as a reader sees it
   * @return the rule's class name, or empty when it carries none
   */
  private static Optional<String> named(Declaration.Type type) {
    return type.annotation(Ruled.class).flatMap(ruled -> ruled.string("value"));
  }

  /**
   * Makes a rule from its class's name, once.
   *
   * @param name the rule's class name
   * @return the rule, or empty when its class can't be loaded here
   */
  private static Optional<Rule> made(String name) {
    return MADE.computeIfAbsent(name, Rule::make);
  }

  /**
   * Loads a rule's class and makes one, by its public constructor taking
   * nothing.
   *
   * <p>
   * The readers give a canonical name, which writes a nested rule, such as
   * {@code Shaped.Check}, with a dot where the class loader wants a
   * {@code $}, so each dot from the right is tried as one in turn.
   *
   * @param name the rule's canonical class name
   * @return the rule, or empty when its class can't be loaded here
   */
  private static Optional<Rule> make(String name) {
    String binary = name;
    while (true) {
      try {
        return Optional.of((Rule) Class.forName(binary, true, Rule.class.getClassLoader()).getConstructor()
            .newInstance());
      } catch (ClassNotFoundException exception) {
        int dot = binary.lastIndexOf('.');
        if (dot < 0) {
          return Optional.empty();
        }
        binary = binary.substring(0, dot) + '$' + binary.substring(dot + 1);
      } catch (ReflectiveOperationException | LinkageError exception) {
        return Optional.empty();
      }
    }
  }
}
