package generator.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class as being a template for generating one or more classes.
 *  
 * <p>Used with {@link Literal} and {@link Template} to describe the classes to generate. 
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.CLASS)
public @interface GeneratorTarget {
	/** The package where the generated class will be placed. Use an empty string for the root package. */
	String packageLocation();
	/** The simple name of the class to generate. Must be a valid Java identifier. */
	String generatedClassName();
	/** Path to the directory containing JSON data files, relative to the project root. */
	String dataDirectory();
}
