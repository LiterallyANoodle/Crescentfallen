package fracture.templates;

import java.util.ArrayList;
import java.util.List;

import javax.lang.model.element.Modifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.ParameterizedTypeName;

import fracture.mod.init.BlockOfCenturium;
import generator.annotation.GeneratorTarget;
import generator.annotation.Once;
import generator.annotation.Template;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

@GeneratorTarget(packageLocation="fracture.mod.init", generatedClassName="BlockInit", dataDirectory="src/main/resources/assets/fracture/templates/")
public class BlockInitTemplate {
	
	// public static final List<Block> BLOCKS = new ArrayList<Block>();
	@Once
	public static FieldSpec blocksArray() {
		return FieldSpec.builder(ParameterizedTypeName.get(ClassName.get(ArrayList.class), ClassName.get(Block.class)), "BLOCKS")
				.addModifiers(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
				.initializer("new $T()", ParameterizedTypeName.get(ClassName.get(ArrayList.class), ClassName.get(Block.class)))
				.build();
	}
	
	
	// public static final Block BLOCK_<name> = new BlockOf<name>("block_<name>", Material.<material>);
	@Template
	public static FieldSpec metaBlockRegistration(JsonNode root) {
		
		String name = root.path("name").asText();
		String properName = name.substring(0, 1).toUpperCase() + name.substring(1);
		
		return FieldSpec.builder(Block.class, "BLOCK_" + name.toUpperCase())
		.addModifiers(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
		.initializer("new $T($S, $T.$L)", "BlockOf" + properName, "block_" + name, Material.class, root.path("material").asText().toUpperCase())
		.build();
	}
	
}

