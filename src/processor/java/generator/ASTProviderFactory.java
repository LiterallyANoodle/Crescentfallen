package generator;

import javax.annotation.processing.ProcessingEnvironment;
import javax.tools.Diagnostic;
import javax.annotation.processing.Messager;

public class ASTProviderFactory {
	
	private static Messager messager;
	
	public static ASTProvider create(ProcessingEnvironment env) {
		
		messager = env.getMessager();
		
		String envClassName = env.getClass().getName();
		
		messager.printMessage(Diagnostic.Kind.NOTE, "ASTProvider: The name of the current ProcessingEnvironment is " + envClassName);
		
		try {
			if (envClassName.contains("javac")) {
				messager.printMessage(Diagnostic.Kind.NOTE, "ASTProvider: The current ProcessingEnvironment appears to be javac. This is the ProcessingEnvironment name: " + envClassName);
				return new JavacASTProvider(env);
			} else if (envClassName.contains("eclipse") || envClassName.contains("jdt")) {
				messager.printMessage(Diagnostic.Kind.NOTE, "ASTProvider: The current ProcessingEnvironment appears to be ECJ. This is the ProcessingEnvironment name: " + envClassName);
				return new EcjASTProvider(env.getOptions().get("project.root"), env);
			} else {
				messager.printMessage(Diagnostic.Kind.WARNING, "ASTProvider: The compiler environment is not recognized: " + envClassName + " - Defaulting to javac implementation");
				return new JavacASTProvider(env);
			}
		} catch (Exception e) {
			messager.printMessage(Diagnostic.Kind.ERROR, "ASTProvider: An unexpected error occurred while instantiating the ASTProvider. Your environment may not be compatible: " + e.getMessage());
		}
		
		return null;
		
	}
}
