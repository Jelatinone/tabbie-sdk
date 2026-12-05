package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.registry.Ruled;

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
@Ruled(Metatabbie.Check.class)
public @interface Home {
}
