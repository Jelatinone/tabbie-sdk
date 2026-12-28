package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Says what a {@link Command command} does, on its record, or what one of its
 * words is, on a component, as users read it in the command's usage: such as
 * {@code minecraft-java:op <player>}, "Makes a player an operator", with
 * {@code player}, "the player's name". It is optional, so a command or word
 * without it shows only its word. It sits nowhere else, by its own rule
 * beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.RECORD_COMPONENT})
@Ruled(Help.OnCommand.class)
public @interface Help {

  /**
   * Returns the help, as users read it.
   *
   * @return what the command does, or what the word is
   */
  String value();

  /**
   * It sits on a command's record, or on one of its words.
   */
  record OnCommand() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      boolean command = switch (element) {
        case Type type -> type instanceof Type.Record && type.is(Command.class);
        case Component component -> component.parent()
            .filter(Type.class::isInstance)
            .map(Type.class::cast)
            .filter(type -> type.is(Command.class))
            .isPresent();
        default -> false;
      };
      return command
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.displaced(OnCommand.class, element.display(), "Help",
              "a command's record, or one of its words"));
    }
  }
}
