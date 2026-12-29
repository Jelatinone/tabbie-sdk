package cat.tabbie.sdk.form;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import cat.tabbie.sdk.sample.SampleCompilation;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.tree.Source;

class FormContractsTest {

  @Test
  void auto_isTheFactoryTheFormMarks() throws IOException {
    Form.Factory<Properties> factory = Form.auto(Properties.class);

    Properties read = factory.of(Source.of("server.properties", "motd=Hi\n"));

    assertEquals(Map.of("motd", "Hi"), read.values());
  }

  @Test
  void auto_ofAFormMarkingNone_isRefused() {
    assertThrows(IllegalArgumentException.class, () -> Form.auto(Unmarked.class));
  }

  @Test
  void autoFactory_thatIsntPublicStaticFromAShape_isRefusedWhenItCompiles() throws IOException {
    SampleCompilation compilation = SampleCompilation.of("samples/Form.Auto.MakesItsForm/Unstatic.java");

    assertEquals(List.of("Unstatic.of is marked @Form.Auto, but doesn't make Unstatic from a shape. Write "
        + "@Form.Auto public static Unstatic of(@NonNull Shape shape)."), compilation.errors());
  }

  @Test
  void secondAutoFactory_isRefusedWhenItCompiles() throws IOException {
    SampleCompilation compilation = SampleCompilation.of("samples/Form.Auto.OnePerForm/Twice.java");

    assertEquals(List.of("Twice.parse is marked @Form.Auto, but so is Twice.of, and form() makes a form with one. "
        + "Leave @Form.Auto on one, and read with the other through form(Factory)."), compilation.errors());
  }

  @Test
  void shapeReadInAFormMarkingNoFactory_isRefusedWhenItCompiles() throws IOException {
    SampleCompilation compilation = SampleCompilation.of("samples/Shaped.FormMadeAutomatically/Unmarked.java");

    assertEquals(List.of("Unmarked.Notes reads Plain, which marks no factory with @Form.Auto, so form() can't make "
        + "it. Mark the public static method making Plain from a shape with @Form.Auto."), compilation.errors());
  }

  /**
   * A form marking no factory, which only an expression of its own reads.
   */
  static final class Unmarked extends Form {

    Unmarked(Shape shape) {
      super(shape);
    }
  }
}
