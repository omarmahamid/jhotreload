package hotreload;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

final class ClassFiles {

	private ClassFiles() {
	}

	static ClassNode read(byte[] classFile) {
		var node = new ClassNode();
		new ClassReader(classFile).accept(node, 0);
		return node;
	}

}
