package jhotreload;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;

final class Fingerprint {

	private static final String NO_CODE = "";

	private static final int CLASS_FILE_VERSION_THAT_NEVER_VARIES = Opcodes.V1_8;

	private Fingerprint() {
	}

	static String ofWholeBody(MethodNode method) {
		return method == null ? NO_CODE : upTo(method, method.instructions.getLast());
	}

	static String upTo(MethodNode method, AbstractInsnNode lastIncluded) {
		var writer = new ClassWriter(0);
		writer.visit(CLASS_FILE_VERSION_THAT_NEVER_VARIES, 0, "fingerprint", null, "java/lang/Object", null);
		var visitor = writer.visitMethod(0, "code", method.desc, null, null);
		visitor.visitCode();
		for (var instruction : method.instructions) {
			if (!(instruction instanceof LineNumberNode) && !(instruction instanceof FrameNode)) {
				instruction.accept(visitor);
			}
			if (instruction == lastIncluded) {
				break;
			}
		}
		visitor.visitMaxs(0, 0);
		visitor.visitEnd();
		writer.visitEnd();
		method.instructions.resetLabels();
		return HexFormat.of().formatHex(sha256(writer.toByteArray()));
	}

	private static byte[] sha256(byte[] bytes) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(bytes);
		}
		catch (NoSuchAlgorithmException missing) {
			throw new IllegalStateException("Every JDK provides SHA-256", missing);
		}
	}

}
