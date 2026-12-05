package cat.tabbie.sdk.distribution;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.moment.Verb;

/**
 * Resumes a running Cat's saving after a {@link Hold}: a void default method
 * of a distribution, such as one typing Java's {@code save-on}. It always
 * follows a hold that held. The nearest resume is the one a distribution uses,
 * and a distribution declares one at most.
 */
@Documented
@Verb
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Resume {
}
