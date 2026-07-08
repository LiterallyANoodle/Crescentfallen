package generator.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field, method, or nested type to be copied verbatim into the generated class.
 * The member's source text will be preserved exactly as written.
 * 
 * <p>Must be used inside a type annotated with {@link GeneratorTarget}.
 */
@Target({ ElementType.CONSTRUCTOR, ElementType.FIELD, ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface Literal {}
