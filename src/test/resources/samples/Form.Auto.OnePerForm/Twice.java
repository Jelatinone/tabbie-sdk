package bad;

import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.tree.Shape;

// A form marking two factories @Form.Auto, though form() makes it with one
public final class Twice extends Form {

  public Twice(Shape shape) {
    super(shape);
  }

  @Form.Auto
  public static Twice of(Shape shape) {
    return new Twice(shape);
  }

  @Form.Auto
  public static Twice parse(Shape shape) {
    return new Twice(shape);
  }
}
