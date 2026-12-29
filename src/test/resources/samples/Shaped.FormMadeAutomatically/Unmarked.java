package bad;

import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.sample.Acme;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.tree.Shape;

// A shape read in a form that marks no factory, so form() can't make it
@Registered("acme:unmarked")
interface Unmarked extends Acme {

  @Shaped("notes")
  interface Notes extends Shaped.File.Of<Plain> {
  }

  final class Plain extends Form {

    public Plain(Shape shape) {
      super(shape);
    }
  }
}
