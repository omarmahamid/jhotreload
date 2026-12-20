package hotreload;

import java.util.ArrayList;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

final class MasterRewriter {

	static final String SIDE_FIELDS = "$$sideFields";

	private static final String SIDE_FIELDS_DESCRIPTOR = "Ljava/util/concurrent/ConcurrentHashMap;";

	private static final String CONSTRUCTOR = "<init>";

	private static final String STATIC_INITIALIZER = "<clinit>";

	private static final int KINDS_LEFT_UNTOUCHED = Opcodes.ACC_INTERFACE | Opcodes.ACC_ANNOTATION | Opcodes.ACC_ENUM
			| Opcodes.ACC_RECORD | Opcodes.ACC_MODULE;

	private static final int WITHOUT_BODY = Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;

	private static final int FIRST_VERSION_WITH_INVOKEDYNAMIC = Opcodes.V1_7;

	private MasterRewriter() {
	}

	static boolean supports(ClassNode node) {
		var majorVersion = node.version & 0xFFFF;
		return (node.access & KINDS_LEFT_UNTOUCHED) == 0 && majorVersion >= FIRST_VERSION_WITH_INVOKEDYNAMIC;
	}

	static byte[] rewrite(ClassNode node) {
		node.fields.add(new FieldNode(
				Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_VOLATILE | Opcodes.ACC_SYNTHETIC, SIDE_FIELDS,
				SIDE_FIELDS_DESCRIPTOR, null, null));
		var hasStaticInitializer = false;
		for (var method : node.methods) {
			if (STATIC_INITIALIZER.equals(method.name)) {
				method.instructions.insert(registration());
				hasStaticInitializer = true;
			}
			else if (CONSTRUCTOR.equals(method.name)) {
				routeSuperCallsThroughTheRuntime(node, method);
			}
			else if ((method.access & WITHOUT_BODY) == 0) {
				replaceBodyWithJumpToCurrentVersion(node, method);
			}
		}
		if (!hasStaticInitializer) {
			node.methods.add(staticInitializerThatOnlyRegisters());
		}
		var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static InsnList registration() {
		var instructions = new InsnList();
		instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/invoke/MethodHandles", "lookup",
				"()Ljava/lang/invoke/MethodHandles$Lookup;", false));
		instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Bootstraps.RUNTIME, "register",
				"(Ljava/lang/invoke/MethodHandles$Lookup;)V", false));
		return instructions;
	}

	private static MethodNode staticInitializerThatOnlyRegisters() {
		var initializer = new MethodNode(Opcodes.ACC_STATIC, STATIC_INITIALIZER, "()V", null, null);
		initializer.instructions.add(registration());
		initializer.instructions.add(new InsnNode(Opcodes.RETURN));
		return initializer;
	}

	private static void routeSuperCallsThroughTheRuntime(ClassNode owner, MethodNode constructor) {
		for (var instruction : constructor.instructions.toArray()) {
			if (!(instruction instanceof MethodInsnNode call)) {
				continue;
			}
			var isSuperMethodCall = call.getOpcode() == Opcodes.INVOKESPECIAL && !CONSTRUCTOR.equals(call.name)
					&& !call.owner.equals(owner.name);
			if (isSuperMethodCall) {
				var site = "(L" + owner.name + ";" + call.desc.substring(1);
				constructor.instructions.set(call, new InvokeDynamicInsnNode(call.name, site, Bootstraps.INVOKE,
						Type.getObjectType(call.owner), Opcodes.INVOKESPECIAL));
			}
		}
	}

	private static void replaceBodyWithJumpToCurrentVersion(ClassNode owner, MethodNode method) {
		var isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
		var instructions = new InsnList();
		var slot = 0;
		if (!isStatic) {
			instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
			slot = 1;
		}
		for (var argument : Type.getArgumentTypes(method.desc)) {
			instructions.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
			slot += argument.getSize();
		}
		var site = isStatic ? method.desc : "(L" + owner.name + ";" + method.desc.substring(1);
		instructions.add(new InvokeDynamicInsnNode(method.name, site, Bootstraps.MASTER, method.access));
		instructions.add(new InsnNode(Type.getReturnType(method.desc).getOpcode(Opcodes.IRETURN)));
		method.instructions = instructions;
		method.tryCatchBlocks = new ArrayList<>();
		method.localVariables = null;
		method.visibleLocalVariableAnnotations = null;
		method.invisibleLocalVariableAnnotations = null;
	}

}
