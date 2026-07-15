package generator;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;

import com.sun.source.util.Trees;

public class JavacASTProvider implements ASTProvider {
	
	private final Trees trees;
	
	JavacASTProvider(ProcessingEnvironment env) {
		this.trees = Trees.instance(env);
	}
	
	@Override
	public String getMemberSource(Element member) {
		return trees.getTree(member).toString();
	}

}
