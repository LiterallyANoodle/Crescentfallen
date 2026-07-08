package generator.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks method that dynamically generates class members for a generated class. 
 * Must return a {@link FieldSpec}, {@link MethodSpec}, or {@link TypeSpec}. 
 * 
 * <p>Must be used inside a type annotated with {@link GeneratorTarget}. 
 * May be used to generate multiple members in a single generated class given multiple JSON input files are available.  
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.CLASS)
public @interface Template {}
