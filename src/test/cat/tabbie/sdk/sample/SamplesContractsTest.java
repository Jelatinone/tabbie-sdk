package cat.tabbie.sdk.sample;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.registry.Registry;

class SamplesContractsTest {

  @Test
  void registry_readsTheSamples_throughTheTestsOwnIndex() throws IOException {
    Registry registry = Registry.load(SamplesContractsTest.class.getClassLoader());

    Optional<Class<?>> acme = registry.named(Identity.parse("acme:base"), Distribution.class)
        .flatMap(Type::reflected);

    assertTrue(registry.refused().isEmpty(), () -> String.format("The samples were refused: %s", registry.refused()));
    assertEquals(Optional.of(Acme.class), acme);
  }

  @Test
  void sample_compiledWithTheProcessor_givesTheErrorsItsRulesReport() throws IOException {
    SampleCompilation compilation = SampleCompilation.of("samples/Build.NothingBeforeOrAfter/Prebuilt.java");

    assertEquals(List.of("Prebuilt.Readying acts before and after a build, but a build runs on Home before any Cat "
        + "has its files, so nothing is before or after it. Make it an At<Build>, saying what the build runs."),
        compilation.errors());
  }
}
