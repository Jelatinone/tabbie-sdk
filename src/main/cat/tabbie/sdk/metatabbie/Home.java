package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * Keeps a record the code keeps in Home, once for every Cat on the machine,
 * rather than with a Cat, such as that a game's licence was accepted. It
 * sits only on a {@link Metatabbie} record, and never beside
 * {@link cat.tabbie.sdk.shape.Untracked @Untracked}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Home.OnKeptRecord.class, Home.NotUntracked.class})
public @interface Home {

  /**
   * {@code @Home} sits only on a record the code keeps.
   */
  record OnKeptRecord() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Metatabbie.Retained retained = Metatabbie.Retained.of(type);
      return type.has(Home.class) && !retained.metatabbie()
          ? Optional.of(Reason.Declaration.displaced(OnKeptRecord.class, type.display(), "Home",
              "a record the code keeps"))
          : Optional.empty();
    }
  }

  /**
   * {@code @Home} never sits beside {@code @Untracked}, which keeps a record
   * aside in the Bed.
   */
  @Require(OnKeptRecord.class)
  record NotUntracked() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.has(Home.class) && type.has(Untracked.class)
          ? Optional.of(Reason.Declaration.contradicting(NotUntracked.class, type.display(), "Home",
              Untracked.class.getSimpleName()))
          : Optional.empty();
    }
  }
}
