package cat.tabbie.sdk.registry.processor;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

/**
 * What every processor of tabbie's annotations shares: the annotations it
 * reads, the source versions it supports, the compiler's utilities, and
 * reporting errors. Each subject's processor extends it and holds only its
 * own rules, run once each round.
 */
@FieldDefaults(level = AccessLevel.PROTECTED, makeFinal = true)
public abstract sealed class Processor extends AbstractProcessor
    permits DeclarationProcessor, RegistrationProcessor {

  /**
   * Canonical names of the annotations the processor reads, or {@code *} for
   * every annotation.
   */
  Set<String> reads;

  /**
   * The compiler's utilities for elements, set when the compiler starts the
   * processor.
   */
  @NonFinal
  Elements elements;

  /**
   * The compiler's utilities for types, set when the compiler starts the
   * processor.
   */
  @NonFinal
  Types types;

  /**
   * Creates a processor reading some annotations.
   *
   * @param reads canonical names of the annotations it reads, or {@code *}
   *              for every annotation
   */
  protected Processor(@NonNull Set<String> reads) {
    this.reads = Set.copyOf(reads);
  }

  @Override
  public final Set<String> getSupportedAnnotationTypes() {
    return reads;
  }

  @Override
  public final SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  @Override
  public final synchronized void init(ProcessingEnvironment environment) {
    super.init(environment);
    elements = environment.getElementUtils();
    types = environment.getTypeUtils();
  }

  @Override
  public final boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    if (!round.processingOver()) {
      round(round);
    }
    return false;
  }

  /**
   * Applies the processor's rules to what one round found.
   *
   * @param round the round
   */
  protected abstract void round(@NonNull RoundEnvironment round);

  /**
   * Lists the types among some elements, and every type nested in them.
   *
   * @param elements elements, such as a round's root elements
   * @return the types, each before those nested in it
   */
  protected static Stream<TypeElement> nested(@NonNull Collection<? extends Element> elements) {
    return ElementFilter.typesIn(elements).stream()
        .flatMap(type -> Stream.concat(Stream.of(type), nested(type.getEnclosedElements())));
  }

  /**
   * Reports an error on an element, failing the compilation.
   *
   * @param element   the element the error is about
   * @param format    message format, as {@link String#format} takes it
   * @param arguments message arguments
   */
  protected void error(@NonNull Element element, @NonNull String format, @NonNull Object... arguments) {
    processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, String.format(format, arguments), element);
  }
}
