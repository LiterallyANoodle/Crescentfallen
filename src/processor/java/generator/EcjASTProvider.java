package generator;

import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;

import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.core.runtime.IProgressMonitor;

public class EcjASTProvider implements ASTProvider {
	
	private final String projectRoot;
	private final Messager messager;
	
	EcjASTProvider(String projectRoot, ProcessingEnvironment env) {
		this.projectRoot = projectRoot;
		this.messager = env.getMessager();
	}
	
	public String getMemberSource(Element member) {
		
		ASTParser parser = ASTParser.newParser(AST.JLS8); 
//		parser.setSource(sourceText.toCharArray());
		parser.setKind(ASTParser.K_COMPILATION_UNIT);
		CompilationUnit cu = (CompilationUnit) parser.createAST(null);
		
		return null;
		
	}
	
}
