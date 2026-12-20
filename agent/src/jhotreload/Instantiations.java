package jhotreload;

import java.util.List;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

final class Instantiations {

	private static final String SITE_NAME = "new";

	private Instantiations() {
	}

	static void routeThroughTheCurrentConstructors(MethodNode method) {
		for (var instruction : method.instructions.toArray()) {
			var isReloadableInstantiation = instruction instanceof TypeInsnNode created
					&& created.getOpcode() == Opcodes.NEW && Registry.isReloadableName(created.desc);
			if (!isReloadableInstantiation) {
				continue;
			}
			var created = (TypeInsnNode) instruction;
			var duplicate = nextExecutable(created);
			var call = constructorCallOf(created);
			if (duplicate == null || duplicate.getOpcode() != Opcodes.DUP || call == null) {
				continue;
			}
			forgetTheUninitializedObject(method, labelAt(created));
			method.instructions.remove(created);
			method.instructions.remove(duplicate);
			var site = Type.getMethodDescriptor(Type.getObjectType(created.desc), Type.getArgumentTypes(call.desc));
			method.instructions.set(call, new InvokeDynamicInsnNode(SITE_NAME, site, Bootstraps.INSTANTIATE));
		}
	}

	private static AbstractInsnNode nextExecutable(AbstractInsnNode instruction) {
		var next = instruction.getNext();
		while (next != null && next.getOpcode() < 0) {
			next = next.getNext();
		}
		return next;
	}

	private static MethodInsnNode constructorCallOf(TypeInsnNode created) {
		var nestedInstantiationsOfTheSameType = 0;
		for (var instruction = created.getNext(); instruction != null; instruction = instruction.getNext()) {
			if (instruction instanceof TypeInsnNode nested && nested.getOpcode() == Opcodes.NEW
					&& nested.desc.equals(created.desc)) {
				nestedInstantiationsOfTheSameType++;
			}
			else if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL
					&& ConstructorSplit.CONSTRUCTOR.equals(call.name) && call.owner.equals(created.desc)) {
				if (nestedInstantiationsOfTheSameType == 0) {
					return call;
				}
				nestedInstantiationsOfTheSameType--;
			}
		}
		return null;
	}

	private static LabelNode labelAt(TypeInsnNode created) {
		for (var previous = created.getPrevious(); previous != null && previous.getOpcode() < 0; previous = previous
			.getPrevious()) {
			if (previous instanceof LabelNode label) {
				return label;
			}
		}
		return null;
	}

	private static void forgetTheUninitializedObject(MethodNode method, LabelNode uninitialized) {
		if (uninitialized == null) {
			return;
		}
		for (var instruction : method.instructions) {
			if (instruction instanceof FrameNode frame) {
				List<Object> stack = frame.stack;
				List<Object> locals = frame.local;
				if (stack != null) {
					stack.removeIf(entry -> entry == uninitialized);
				}
				if (locals != null) {
					locals.replaceAll(entry -> entry == uninitialized ? Opcodes.TOP : entry);
				}
			}
		}
	}

}
