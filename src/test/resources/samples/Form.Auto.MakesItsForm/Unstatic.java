package bad;

import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.tree.Shape;

// A form whose @Form.Auto factory isn't static, so nothing can call it without a form already
public final class Unstatic extends Form {

  public Unstatic(Shape shape) {
    super(shape);
  }

  @Form.Auto
  public Unstatic of(Shape shape) {
    return new Unstatic(shape);
  }
}
