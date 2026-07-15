package generator;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auto.service.AutoService;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.TypeSpec;
import com.sun.source.util.Trees;

import generator.annotation.GeneratorTarget;
import generator.annotation.Literal;
import generator.annotation.Template;

@AutoService(Processor.class)
public class JsonClassGenerator extends AbstractProcessor {
	
	private Types typeUtils;
	private Elements elementUtils;
	private Filer filer;
	private Messager messager;
	private Trees trees;
	
	@Override
	public synchronized void init(ProcessingEnvironment env) {
		
		super.init(env);
		typeUtils = env.getTypeUtils();
		elementUtils = env.getElementUtils();
		filer = env.getFiler();
		messager = env.getMessager();
		
		// obtain Trees in an IDE-agnostic way
		try {
		    trees = Trees.instance(unwrapProcessingEnvironment(env));
		} catch (IllegalArgumentException e) {
		    trees = null;
		    messager.printMessage(Diagnostic.Kind.NOTE, 
		        "Trees unavailable. env class: " + env.getClass().getName());
		}
		
	}
	
	@Override
	public Set<String> getSupportedAnnotationTypes() {
		Set<String> annotations = new LinkedHashSet<String>();
		annotations.add(GeneratorTarget.class.getCanonicalName());
		annotations.add(Literal.class.getCanonicalName());
		annotations.add(Template.class.getCanonicalName());
		return annotations;		
	}
	
	@Override
	public SourceVersion getSupportedSourceVersion() {
		return SourceVersion.latestSupported();
	}
	
	@Override 
	public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
		
		ProcessorResult finalResult = new ProcessorResult();
		finalResult.merge(annotationPreValidation(roundEnv));
		if (!finalResult.errored) {
			finalResult.merge(buildAll(annotations, roundEnv));
		}
		
		for (ProcessorMessage msg : finalResult.messages) {
			messager.printMessage(msg.kind, msg.message, msg.element);
		}
		
		return true;
	}
	
	private ProcessorResult buildAll(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
		
		ProcessorResult result = new ProcessorResult();
		
		for (Element generatorTargetElement : roundEnv.getElementsAnnotatedWith(GeneratorTarget.class)) {
			
			TypeElement generatorTargetClass  = (TypeElement) generatorTargetElement;
			GeneratorTarget annotation = generatorTargetElement.getAnnotation(GeneratorTarget.class);
			
			// load data
			List<JsonNode> data;
			try {
				
				String projectRoot = processingEnv.getOptions().get("project.root");
				if (null == projectRoot) {
					result.error(
							"project.root processor option is not set. " +
							"For Eclipse: add processorOptions(['project.root': projectDir.absolutePath]) to the eclipse.jdt.apt block in build.gradle and re-run ./gradlew eclipse. " +
							"For Gradle builds: add options.compilerArgs += [\"-Aproject.root=${projectDir}\"] to the compileJava block in build.gradle.",
							generatorTargetElement
					);
					continue;
				}
				
				File dataDir = new File(projectRoot, annotation.dataDirectory());
				File[] jsonFiles = dataDir.listFiles((dir, name) -> name.endsWith(".json"));
				if (null == jsonFiles) {
					result.error(
							"@GeneratorTarget dataDirectory does not exist, is not a directory, or contains no files ending with .json: " + annotation.dataDirectory(),
							generatorTargetElement
					);
					continue;
				}
				
				data = loadJson(jsonFiles);
				
			} catch (IOException e) {
				result.error(
						"@GeneratorTarget dataDirectory could not be read: " + e.getMessage(), 
						generatorTargetElement
				);
				continue;
			}		
			
			for (Element enclosed : generatorTargetClass.getEnclosedElements()) {
				if (null != enclosed.getAnnotation(Template.class)) {
					result.merge(buildTemplates(enclosed, generatorTargetElement, data));
				}
				if (null != enclosed.getAnnotation(Literal.class)) {
					// copy literal
				}
			}
			
		}
		
		return result;
		
	}
	
	private ProcessorResult buildTemplates(Element template, Element generatorTarget, List<JsonNode> data) {
		
		ProcessorResult result = new ProcessorResult();
		
		try {
			
			Class<?> templateClass = Class.forName(
					((TypeElement) generatorTarget).getQualifiedName().toString()
					);
			
			java.lang.reflect.Method method = templateClass.getMethod(template.getSimpleName().toString(), JsonNode.class);
			
			List<AnySpec> anySpecs = new ArrayList<>();
			for (JsonNode node : data) {
				
				AnySpec anySpec;			
				Object spec = method.invoke(null, node);
				
				if (spec instanceof FieldSpec) {
					anySpec = new AnySpec((FieldSpec) spec);
				} else if (spec instanceof MethodSpec) {
					anySpec = new AnySpec((MethodSpec) spec);
				} else if (spec instanceof TypeSpec) {
					anySpec = new AnySpec((TypeSpec) spec);
				} else {
					result.error(
							"@Template method returned an unexpected type",
							template
					);
					return result;
				}
				
				anySpecs.add(anySpec);
				
			}
			
			if (result.members.containsKey(generatorTarget)) {
				result.members.get(generatorTarget).addAll(anySpecs);
			} else {
				result.members.put(generatorTarget, anySpecs);
			}
			
		} catch (ClassNotFoundException e) {
			result.error(
					"@Template was unexpectedly not enclosed in a @GeneratorTarget: " + e.getMessage(),
					template
			);
		} catch (NoSuchMethodException e) {
			result.error(
					"@Template was unexpectedly not applied to a method: " + e.getMessage(),
					template
			);
		} catch (IllegalArgumentException e) {
			result.error(
					"@Template method unexpectedly had the wrong signature: " + e.getMessage(),
					template
			);
		} catch (InvocationTargetException e) {
			result.error(
					"@Template method threw an exception: " + e.getCause().getMessage(),
					template
			);
		} catch (IllegalAccessException e) {
			result.error(
					"@Target was unexpectedly an inaccessible method: " + e.getMessage(),
					template
			);
		} catch (Exception e) {
			result.error(
					"@Template ran into an unexpected exception: " + e.getMessage(), 
					template
			);
		}
		
		return result;
	}
	
	private ProcessorResult buildLiterals(Element literal, Element generatorTarget) {
		
		ProcessorResult result = new ProcessorResult();
		
		LiteralKind kind;
		switch (literal.getKind()) {
			case FIELD: 
				kind = LiteralKind.FIELD;
				break;
			case METHOD:
				kind = LiteralKind.METHOD;
				break;
			case CLASS:
				kind = LiteralKind.TYPE;
				break;
			default:
				result.error(
						"@Literal was an unexpected element kind: " + literal.getKind().toString(),
						literal
				);
				return result;
		}
		
		
		
		return result; 
		
	}
	
	private ProcessorResult annotationPreValidation(RoundEnvironment roundEnv) {
		
		// ProcessorResult.errored is WRITE ONLY in the validation checks. It should never be READ to be used in control flow during validation.
		// AFTER validation, errored can be read to see if it is safe to generate the classes. 
		ProcessorResult result = new ProcessorResult();
		
		// TODO add a validation NOTE for the processing environment
		
		for (Element generatorTargetElement : roundEnv.getElementsAnnotatedWith(GeneratorTarget.class)) {
			
			GeneratorTarget annotation = generatorTargetElement.getAnnotation(GeneratorTarget.class);
			String packageLocation = annotation.packageLocation();
			String generatedClassName = annotation.generatedClassName();
			
			// packageLocation validation
			if ("".equals(packageLocation)) {
				result.note(
						"@GeneratorTarget has no packageLocation - Generated class will be placed in the root package", 
						generatorTargetElement
				);
			} else {
				String[] packagePaths = packageLocation.split("\\.");
				boolean badPath = false;
				for (int i = 0; i < packagePaths.length; i++) {
					if (!isValidJavaIdentifier(packagePaths[i])) {
						result.error(
								"@GeneratorTarget requires packageLocation to be a valid package name", 
								generatorTargetElement
						);
						badPath = true;
						break;
					}
				}
				// badPath is used locally to break the loop without reading from ProcessorResult.errored (see comment above errored definition)
				if (badPath) {
					continue;
				}
			}
			
			// generatedClassName validation
			if ("".equals(generatedClassName)) {
				result.error( 
						"@GeneratorTarget requires generatedClassName to be defined", 
						generatorTargetElement
				);
				continue;
			} else if (!isValidJavaIdentifier(generatedClassName)) {
				result.error(
						"@GeneratorTarget requires generatedClassName to be a valid class name", 
						generatorTargetElement
				);
				continue;
			}
			
		}
		
		for (Element literalElement : roundEnv.getElementsAnnotatedWith(Literal.class)) {
			
			// Check that the @Literal annotation is inside of a type with the @GeneratorTarget annotation.
			Element enclosing = literalElement.getEnclosingElement();
			if (null == enclosing.getAnnotation(GeneratorTarget.class)) {
				result.error( 
						"@Literal can only be used inside a type annotated with @GeneratorTarget", 
						literalElement
				);
				continue;
			}
			
		}
		
		for (Element templateElement : roundEnv.getElementsAnnotatedWith(Template.class)) {
			
			ExecutableElement templateMethod = (ExecutableElement) templateElement;
			
			// Check that the @Template annotation is inside of a type with the @GeneratorTarget annotation.
			Element enclosing = templateElement.getEnclosingElement();
			if (null == enclosing.getAnnotation(GeneratorTarget.class)) {
				result.error( 
						"@Template can only be used inside a type annotated with @GeneratorTarget", 
						templateElement
				);
				continue;
			}
			
			if (!templateMethod.getModifiers().contains(Modifier.PUBLIC)) {
				result.error( 
						"@Template methods must be public", 
						templateElement
				);
				continue;
			}
			
			if (!templateMethod.getModifiers().contains(Modifier.STATIC)) {
				result.error(
						"@Template methods must be static", 
						templateElement
				);
				continue;
			}
			
			TypeMirror returnType = templateMethod.getReturnType();
			boolean validReturn = typeUtils.isSameType(returnType, elementUtils.getTypeElement("com.squareup.javapoet.FieldSpec").asType())
				    || typeUtils.isSameType(returnType, elementUtils.getTypeElement("com.squareup.javapoet.MethodSpec").asType())
				    || typeUtils.isSameType(returnType, elementUtils.getTypeElement("com.squareup.javapoet.TypeSpec").asType());
			if (!validReturn) {
				result.error( 
						"@Template must return a FieldSpec, MethodSpec, or TypeSpec", 
						templateElement
				);
				continue;
			}
			
			List<? extends VariableElement> templateParams = templateMethod.getParameters();
			if (1 != templateParams.size() || !typeUtils.isSameType(templateParams.get(0).asType(), elementUtils.getTypeElement("com.fasterxml.jackson.databind.JsonNode").asType())) {
				result.error( 
						"@Template methods must take exactly one JsonNode parameter", 
						templateElement
				);
				continue;
			}
			
		}
		
		return result;
		
	}
	
	private boolean isValidJavaIdentifier(String name) {
		if (null == name || "".equals(name)) {
			return false;
		}
		if (!Character.isJavaIdentifierStart(name.charAt(0))) {
			return false;
		}
		for (int i = 1; i < name.length(); i++) {
			if (!Character.isJavaIdentifierPart(name.charAt(i))) {
				return false;
			}
		}
		return true;
	}
	
	private List<JsonNode> loadJson(File[] jsonFiles) throws IOException {
		
		ObjectMapper objectMapper = new ObjectMapper();
		List<JsonNode> jsonNodes = new ArrayList<JsonNode>();
		for (File file : jsonFiles) {
			jsonNodes.add(objectMapper.readTree(file));
		}
		
		return jsonNodes;
		
	}
	
	private ProcessingEnvironment unwrapProcessingEnvironment(ProcessingEnvironment env) {
		
		try {
			
			// Eclipse
			Class<?> apiWrappers = env.getClass()
					.getClassLoader()
					.loadClass("org.eclipse.jdt.internal.apt.pluggable.core.dispatch.IdeProcessingEnvImpl");
			java.lang.reflect.Field delegateField = apiWrappers.getDeclaredField("_compilerEnv");
			delegateField.setAccessible(true);
			ProcessingEnvironment unwrapped = (ProcessingEnvironment) delegateField.get(env);
			return (null != unwrapped) ? unwrapped : env;
			
		} catch (Throwable ignored) {
			messager.printMessage(
					Diagnostic.Kind.NOTE, 
					"Problem unwrapping processing environment: " + ignored.getMessage()
			);
			return env; // not in an IDE compiler environment
		}
		
	}
	
	private static enum LiteralKind { FIELD, METHOD, TYPE }
	
	private static class ProcessorMessage {
		final Diagnostic.Kind kind;
		final String message;
		final Element element;
		
		ProcessorMessage(Diagnostic.Kind kind, String message, Element element) {
			this.kind = kind;
			this.message = message;
			this.element = element; 
		}
	}
	
	private static class AnySpec {
		final FieldSpec field;
		final MethodSpec method;
		final TypeSpec type;
		final CodeBlock literal;
		final LiteralKind literalKind;
		
		AnySpec(FieldSpec field) { 
			this.field = field; 
			this.method = null;
			this.type = null;
			this.literal = null;
			this.literalKind = null;
		}
		AnySpec(MethodSpec method) {
			this.field = null;
			this.method = method;
			this.type = null;
			this.literal = null;
			this.literalKind = null;
		}
		AnySpec(TypeSpec type) { 
			this.field = null;
			this.method = null;
			this.type = type;
			this.literal = null;
			this.literalKind = null; 
		}
		AnySpec(CodeBlock literal, LiteralKind kind) { 
			this.field = null;
			this.method = null;
			this.type = null;
			this.literal = literal;
			this.literalKind = kind;
		}	
	}
	
	private static class ProcessorResult {
		final List<ProcessorMessage> messages = new ArrayList<ProcessorMessage>();
		final Map<Element, List<AnySpec>> members = new LinkedHashMap<Element, List<AnySpec>>();
		boolean errored = false;
		
		void error(String message, Element element) {
	        messages.add(new ProcessorMessage(Diagnostic.Kind.ERROR, message, element));
	        errored = true;
	    }
		
		void warning(String message, Element element) {
	        messages.add(new ProcessorMessage(Diagnostic.Kind.WARNING, message, element));
	    }
		
		void mandatoryWarning(String message, Element element) {
	        messages.add(new ProcessorMessage(Diagnostic.Kind.MANDATORY_WARNING, message, element));
	    }

	    void note(String message, Element element) {
	        messages.add(new ProcessorMessage(Diagnostic.Kind.NOTE, message, element));
	    }
	    
	    void other(String message, Element element) {
	        messages.add(new ProcessorMessage(Diagnostic.Kind.OTHER, message, element));
	    }

	    void merge(ProcessorResult other) {
	        messages.addAll(other.messages);
	        errored |= other.errored;
	        for (Map.Entry<Element, List<AnySpec>> entry : other.members.entrySet()) {
	        	if (members.containsKey(entry.getKey())) {
	        		members.get(entry.getKey()).addAll(entry.getValue());
	        	} else {
	        		members.put(entry.getKey(), entry.getValue());
	        	}
	        }
	    }
	}

}
