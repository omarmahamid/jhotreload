package jhotreload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

final class ConstructorSplit {

	static final String CONSTRUCTOR = "<init>";

	static final String BODY = "$$init";

	static final String DELEGATION = "$$delegation";

	private ConstructorSplit() {
	}

	static String bodyDescriptor(ClassNode owner, MethodNode constructor) {
		return "(L" + owner.name + ";" + constructor.desc.substring(1);
	}

	static boolean delegatesToSuperclass(ClassNode owner, MethodNode constructor) {
		return !delegationCall(owner, constructor).owner.equals(owner.name);
	}

	static MethodInsnNode delegationCall(ClassNode owner, MethodNode constructor) {
		var instantiationsInTheArguments = 0;
		for (var instruction : constructor.instructions) {
			if (instruction instanceof TypeInsnNode created && created.getOpcode() == Opcodes.NEW
					&& isOwnerOrSuperclass(owner, created.desc)) {
				instantiationsInTheArguments++;
			}
			else if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL
					&& CONSTRUCTOR.equals(call.name) && isOwnerOrSuperclass(owner, call.owner)) {
				if (instantiationsInTheArguments == 0) {
					return call;
				}
				instantiationsInTheArguments--;
			}
		}
		throw new IllegalArgumentException(
				"Constructor " + owner.name + constructor.desc + " never calls super(...) or this(...)");
	}

	static MethodNode detachBody(ClassNode owner, MethodNode constructor) {
		var call = delegationCall(owner, constructor);
		refuseLocalsCarriedPastTheDelegation(owner, constructor, call);
		var callIndex = constructor.instructions.indexOf(call);
		var body = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, BODY, bodyDescriptor(owner, constructor),
				null, constructor.exceptions.toArray(String[]::new));
		body.tryCatchBlocks = new ArrayList<>();
		for (var block : constructor.tryCatchBlocks) {
			if (constructor.instructions.indexOf(block.start) > callIndex) {
				body.tryCatchBlocks.add(block);
			}
		}
		constructor.tryCatchBlocks.removeAll(body.tryCatchBlocks);
		var instruction = call.getNext();
		while (instruction != null) {
			var next = instruction.getNext();
			constructor.instructions.remove(instruction);
			body.instructions.add(instruction);
			instruction = next;
		}
		body.maxStack = constructor.maxStack;
		body.maxLocals = constructor.maxLocals;
		constructor.localVariables = null;
		constructor.visibleLocalVariableAnnotations = null;
		constructor.invisibleLocalVariableAnnotations = null;
		return body;
	}

	static String delegationDescriptor(MethodNode constructor) {
		return "(L" + Delegation.INTERNAL_NAME + ";" + constructor.desc.substring(1);
	}

	static MethodNode turnedIntoItsDelegation(ClassNode owner, MethodNode constructorWithoutItsBody) {
		var method = constructorWithoutItsBody;
		var call = (MethodInsnNode) method.instructions.getLast();
		for (var instruction : method.instructions.toArray()) {
			if (instruction instanceof FieldInsnNode assigned && assigned.getOpcode() == Opcodes.PUTFIELD
					&& assigned.owner.equals(owner.name)) {
				method.instructions.set(assigned,
						new InvokeDynamicInsnNode(assigned.name,
								"(L" + Delegation.INTERNAL_NAME + ";" + assigned.desc + ")V",
								Bootstraps.EARLY_ASSIGNMENT));
			}
			else if (instruction instanceof FrameNode frame) {
				describeTheObjectUnderConstructionAsTheDelegation(frame.local);
				describeTheObjectUnderConstructionAsTheDelegation(frame.stack);
			}
		}
		method.instructions.set(call,
				new InvokeDynamicInsnNode("delegate", "(L" + Delegation.INTERNAL_NAME + ";" + call.desc.substring(1),
						Bootstraps.DELEGATION, Type.getObjectType(call.owner), call.desc));
		method.instructions.add(new InsnNode(Opcodes.RETURN));
		method.desc = delegationDescriptor(method);
		method.name = DELEGATION;
		method.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
		return method;
	}

	private static void describeTheObjectUnderConstructionAsTheDelegation(List<Object> frameEntries) {
		if (frameEntries != null) {
			frameEntries.replaceAll(
					entry -> Opcodes.UNINITIALIZED_THIS.equals(entry) ? Delegation.INTERNAL_NAME : entry);
		}
	}

	private static void refuseLocalsCarriedPastTheDelegation(ClassNode owner, MethodNode constructor,
			MethodInsnNode call) {
		var firstSlotThatIsNotAParameter = Type.getArgumentsAndReturnSizes(constructor.desc) >> 2;
		var assignedBefore = new HashSet<Integer>();
		for (AbstractInsnNode instruction = constructor.instructions.getFirst(); instruction != call; instruction = instruction
			.getNext()) {
			var slot = slotWrittenBy(instruction);
			if (slot >= firstSlotThatIsNotAParameter) {
				assignedBefore.add(slot);
			}
		}
		var accessedAfter = new HashSet<Integer>();
		for (var instruction = call.getNext(); instruction != null; instruction = instruction.getNext()) {
			var read = slotReadBy(instruction);
			if (assignedBefore.contains(read) && !accessedAfter.contains(read)) {
				throw new IllegalArgumentException("Constructor " + owner.name + constructor.desc
						+ " reads a local variable it assigned before super(...) or this(...)");
			}
			accessedAfter.add(read);
			accessedAfter.add(slotWrittenBy(instruction));
		}
	}

	private static int slotWrittenBy(AbstractInsnNode instruction) {
		if (instruction instanceof IincInsnNode increment) {
			return increment.var;
		}
		var isStore = instruction.getOpcode() >= Opcodes.ISTORE && instruction.getOpcode() <= Opcodes.ASTORE;
		return isStore ? ((VarInsnNode) instruction).var : -1;
	}

	private static int slotReadBy(AbstractInsnNode instruction) {
		if (instruction instanceof IincInsnNode increment) {
			return increment.var;
		}
		var isLoad = instruction.getOpcode() >= Opcodes.ILOAD && instruction.getOpcode() <= Opcodes.ALOAD;
		return isLoad ? ((VarInsnNode) instruction).var : -1;
	}

	private static boolean isOwnerOrSuperclass(ClassNode owner, String internalName) {
		return internalName.equals(owner.name) || internalName.equals(owner.superName);
	}

}
