import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

public final class RelocateAsm {

	private static final String ORIGINAL = "org/objectweb/asm/";

	private static final String RELOCATED = "jhotreload/asm/";

	private RelocateAsm() {
	}

	public static void main(String[] arguments) throws IOException {
		var source = Path.of(arguments[0]);
		var target = Path.of(arguments[1]);
		var remapper = new Remapper(org.objectweb.asm.Opcodes.ASM9) {
			@Override
			public String map(String internalName) {
				return internalName.startsWith(ORIGINAL) ? RELOCATED + internalName.substring(ORIGINAL.length())
						: internalName;
			}
		};
		try (var paths = Files.walk(source)) {
			for (var path : (Iterable<Path>) paths.filter(each -> each.toString().endsWith(".class"))::iterator) {
				var writer = new ClassWriter(0);
				new ClassReader(Files.readAllBytes(path)).accept(new ClassRemapper(writer, remapper), 0);
				var relative = source.relativize(path).toString();
				var relocated = relative.startsWith(ORIGINAL) ? RELOCATED + relative.substring(ORIGINAL.length())
						: relative;
				var destination = target.resolve(relocated);
				Files.createDirectories(destination.getParent());
				Files.write(destination, writer.toByteArray());
			}
		}
	}

}
