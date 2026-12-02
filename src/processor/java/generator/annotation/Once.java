package generator.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field, method, or nested type to be copied once into the generated class.
 * The member's source text takes no parameters and is not a template.
 * 
 * <p>Must be used inside a type annotated with {@link GeneratorTarget}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.CLASS)
public @interface Once {}
