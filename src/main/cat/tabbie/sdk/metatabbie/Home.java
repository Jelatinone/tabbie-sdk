package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Collared;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * Keeps a record the code keeps in Home, once for every Cat on the machine,
 * rather than with a Cat, such as that a game's licence was accepted. It
 * sits only on a {@link Metatabbie} record, and never beside
 * {@link cat.tabbie.sdk.shape.Collared @Collared} or
 * {@link cat.tabbie.sdk.shape.Untracked @Untracked}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Home.OnKeptRecord.class, Home.NotCollaredOrUntracked.class})
public @interface Home {

  /**
   * {@code @Home} sits only on a record the code keeps.
   *
   * @param type     the declared type
   * @param retained what it keeps
   */
  record OnKeptRecord(@NonNull Declaration.Type type, @NonNull Metatabbie.Retained retained) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.has(Home.class) && !retained.metatabbie()
          ? Optional.of(Reason.Declaration.displaced(OnKeptRecord.class, type.display(), "Home",
              "a record the code keeps"))
          : Optional.empty();
    }
  }

  /**
   * {@code @Home} never sits beside {@code @Collared} or {@code @Untracked},
   * which keep a record elsewhere.
   *
   * @param type the declared type
   */
  @Rule.After(OnKeptRecord.class)
  record NotCollaredOrUntracked(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return Stream.<Class<? extends Annotation>>of(Collared.class, Untracked.class)
          .filter(other -> type.has(Home.class) && type.has(other))
          .findFirst()
          .map(other -> Reason.Declaration.contradicting(NotCollaredOrUntracked.class, type.display(), "Home",
              other.getSimpleName()));
    }
  }
}
