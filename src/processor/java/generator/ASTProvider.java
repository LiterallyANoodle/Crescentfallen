package generator;

import javax.lang.model.element.Element;

public interface ASTProvider {
	public String getMemberSource(Element member);
}
