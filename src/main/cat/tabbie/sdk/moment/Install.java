package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Says the lock's files for a shape's owner go here: a distribution's build,
 * or each of a family's add-ons. Import reads them back by hash. How a file
 * goes in follows from the shape's kind: a File or Files shape takes a copy of
 * the file, named as {@code {name}} says, and a Folder or Folders shape unpacks
 * it into a folder of that name. The shape's form is read over what was laid
 * in, so content the form refuses fails the install before anything is
 * placed. On a distribution or family itself, which is the Cat's root, each
 * file unpacks over the root.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Install {
}
