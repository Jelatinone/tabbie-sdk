package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * Says the lock's files for a shape's owner go here: a distribution's build,
 * or each of a family's add-ons. Import reads them back by hash. How a file
 * goes in follows from the shape's kind: a File or Files shape takes a copy of
 * the file, named as {@code {name}} says, and a Folder or Folders shape unpacks
 * it into a folder of that name. The shape's form is read over what was laid
 * in, so content the form refuses fails the install before anything is
 * placed. On a distribution or family itself, which is the Cat's root, each
 * file unpacks over the root. Anywhere else it would install nothing, so it
 * is refused there, by its own rule beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Install.OnShapeOrRoot.class)
public @interface Install {

  /**
   * It sits on a shape, or on a registered type itself, the Cat's root, since
   * files are installed nowhere else.
   */
  record OnShapeOrRoot() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      return type.has(Install.class) && layout.kind().isEmpty() && !type.has(Registered.class)
          ? Optional.of(Reason.Declaration.displaced(OnShapeOrRoot.class, type.display(), "Install",
              "a shape or a registered type"))
          : Optional.empty();
    }
  }
}
