package jhotreload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
		var assignedBeforeTheCall = localsAssignedBefore(constructor, call);
		refuseReadingLocalsAssignedBeforeTheCall(owner, constructor, call, assignedBeforeTheCall);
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
		forgetLocalsTheBodyNeverReceives(body, assignedBeforeTheCall);
		body.maxStack = constructor.maxStack;
		body.maxLocals = constructor.maxLocals;
		constructor.localVariables = null;
		constructor.visibleLocalVariableAnnotations = null;
		constructor.invisibleLocalVariableAnnotations = null;
		return body;
	}

	private static Set<Integer> localsAssignedBefore(MethodNode constructor, MethodInsnNode call) {
		var firstSlotThatIsNotAParameter = Type.getArgumentsAndReturnSizes(constructor.desc) >> 2;
		var assigned = new HashSet<Integer>();
		for (AbstractInsnNode instruction = constructor.instructions.getFirst(); instruction != call; instruction = instruction
			.getNext()) {
			var slot = slotWrittenBy(instruction);
			if (slot >= firstSlotThatIsNotAParameter) {
				assigned.add(slot);
			}
		}
		return assigned;
	}

	private static void refuseReadingLocalsAssignedBeforeTheCall(ClassNode owner, MethodNode constructor,
			MethodInsnNode call, Set<Integer> assignedBeforeTheCall) {
		var accessedAfter = new HashSet<Integer>();
		for (var instruction = call.getNext(); instruction != null; instruction = instruction.getNext()) {
			var read = slotReadBy(instruction);
			if (assignedBeforeTheCall.contains(read) && !accessedAfter.contains(read)) {
				throw new IllegalArgumentException("Constructor " + owner.name + constructor.desc
						+ " reads a local variable it assigned before super(...) or this(...)");
			}
			accessedAfter.add(read);
			accessedAfter.add(slotWrittenBy(instruction));
		}
	}

	private static void forgetLocalsTheBodyNeverReceives(MethodNode body, Set<Integer> assignedBeforeTheCall) {
		var assignedByTheBody = new HashSet<Integer>();
		for (var instruction : body.instructions) {
			assignedByTheBody.add(slotWrittenBy(instruction));
			if (instruction instanceof FrameNode frame && frame.local != null) {
				var slot = 0;
				for (var index = 0; index < frame.local.size(); index++) {
					var entry = frame.local.get(index);
					if (assignedBeforeTheCall.contains(slot) && !assignedByTheBody.contains(slot)) {
						frame.local.set(index, Opcodes.TOP);
					}
					slot += Opcodes.LONG.equals(entry) || Opcodes.DOUBLE.equals(entry) ? 2 : 1;
				}
			}
		}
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
		method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
		var slot = 1;
		for (var parameter : Type.getArgumentTypes(method.desc)) {
			method.instructions.add(new VarInsnNode(parameter.getOpcode(Opcodes.ILOAD), slot));
			slot += parameter.getSize();
		}
		method.instructions.add(new InvokeDynamicInsnNode("arguments", delegationDescriptor(method),
				Bootstraps.ARGUMENTS_FOR_THE_BODY));
		method.instructions.add(new InsnNode(Opcodes.RETURN));
		method.maxStack = Math.max(method.maxStack, slot);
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
