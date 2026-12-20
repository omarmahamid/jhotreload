package jhotreload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

final class FieldInitializers {

	private static final String NAME_PREFIX = "$$initial$";

	private static final String STATIC_INITIALIZER = "<clinit>";

	private FieldInitializers() {
	}

	private record Statement(int first, int last) {
	}

	static Map<MemberKey, MethodNode> of(ClassNode owner) {
		var initializers = new LinkedHashMap<MemberKey, MethodNode>();
		Map<MemberKey, MethodNode> sharedByEveryConstructor = null;
		for (var method : owner.methods) {
			if (STATIC_INITIALIZER.equals(method.name)) {
				initializers.putAll(assignmentsThatAlwaysRun(owner, method, null, true));
			}
			else if (ConstructorSplit.CONSTRUCTOR.equals(method.name)
					&& ConstructorSplit.delegatesToSuperclass(owner, method)) {
				var assignments = assignmentsThatAlwaysRun(owner, method,
						ConstructorSplit.delegationCall(owner, method), false);
				if (sharedByEveryConstructor == null) {
					sharedByEveryConstructor = assignments;
				}
				else {
					sharedByEveryConstructor.keySet().retainAll(assignments.keySet());
				}
			}
		}
		if (sharedByEveryConstructor != null) {
			initializers.putAll(sharedByEveryConstructor);
		}
		return initializers;
	}

	private static Map<MemberKey, MethodNode> assignmentsThatAlwaysRun(ClassNode owner, MethodNode method,
			AbstractInsnNode startAfter, boolean isStatic) {
		var instructions = method.instructions.toArray();
		var stackDepths = stackDepthBeforeEachInstruction(owner, method);
		var assignments = new LinkedHashMap<MemberKey, MethodNode>();
		var index = startAfter == null ? 0 : method.instructions.indexOf(startAfter) + 1;
		while (true) {
			var first = nextExecutable(instructions, index);
			if (first < 0 || stackDepths[first] != 0) {
				return assignments;
			}
			var last = first;
			var following = nextExecutable(instructions, last + 1);
			while (following >= 0 && stackDepths[following] > 0) {
				last = following;
				following = nextExecutable(instructions, last + 1);
			}
			var statement = new Statement(first, last);
			if (assignsAFieldOf(owner, instructions, stackDepths, statement, isStatic)
					&& dependsOnNothingButTheObject(method, instructions, statement, isStatic)) {
				var assigned = (FieldInsnNode) instructions[last];
				assignments.putIfAbsent(new MemberKey(assigned.name, assigned.desc),
						initializer(owner, method, instructions, statement, isStatic));
			}
			else if (leavesTheStraightLine(instructions, statement)) {
				return assignments;
			}
			index = last + 1;
		}
	}

	private static int[] stackDepthBeforeEachInstruction(ClassNode owner, MethodNode method) {
		Frame<BasicValue>[] frames;
		try {
			frames = new Analyzer<>(new BasicInterpreter()).analyze(owner.name, method);
		}
		catch (AnalyzerException failure) {
			throw new IllegalArgumentException("Could not analyse " + owner.name + "." + method.name + method.desc,
					failure);
		}
		var depths = new int[frames.length];
		for (var index = 0; index < frames.length; index++) {
			depths[index] = frames[index] == null ? -1 : frames[index].getStackSize();
		}
		return depths;
	}

	private static int nextExecutable(AbstractInsnNode[] instructions, int from) {
		for (var index = from; index < instructions.length; index++) {
			if (instructions[index].getOpcode() >= 0) {
				return index;
			}
		}
		return -1;
	}

	private static boolean assignsAFieldOf(ClassNode owner, AbstractInsnNode[] instructions, int[] stackDepths,
			Statement statement, boolean isStatic) {
		if (!(instructions[statement.last()] instanceof FieldInsnNode assigned) || !assigned.owner.equals(owner.name)) {
			return false;
		}
		if (isStatic) {
			return assigned.getOpcode() == Opcodes.PUTSTATIC && stackDepths[statement.last()] == 1;
		}
		return assigned.getOpcode() == Opcodes.PUTFIELD && stackDepths[statement.last()] == 2
				&& loadsTheObject(instructions[statement.first()]);
	}

	private static boolean dependsOnNothingButTheObject(MethodNode method, AbstractInsnNode[] instructions,
			Statement statement, boolean isStatic) {
		for (var index = statement.first(); index < statement.last(); index++) {
			var instruction = instructions[index];
			var usesALocalVariable = instruction instanceof IincInsnNode
					|| instruction instanceof VarInsnNode && (isStatic || !loadsTheObject(instruction));
			if (usesALocalVariable || endsOrSwitches(instruction)) {
				return false;
			}
			if (instruction instanceof JumpInsnNode jump && !isInside(method, statement, jump.label)) {
				return false;
			}
		}
		for (var block : method.tryCatchBlocks) {
			var overlaps = method.instructions.indexOf(block.start) <= statement.last()
					&& method.instructions.indexOf(block.end) >= statement.first();
			if (overlaps) {
				return false;
			}
		}
		return true;
	}

	private static boolean leavesTheStraightLine(AbstractInsnNode[] instructions, Statement statement) {
		for (var index = statement.first(); index <= statement.last(); index++) {
			if (instructions[index] instanceof JumpInsnNode || endsOrSwitches(instructions[index])) {
				return true;
			}
		}
		return false;
	}

	private static boolean endsOrSwitches(AbstractInsnNode instruction) {
		var opcode = instruction.getOpcode();
		return instruction instanceof TableSwitchInsnNode || instruction instanceof LookupSwitchInsnNode
				|| opcode == Opcodes.ATHROW || opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN;
	}

	private static boolean loadsTheObject(AbstractInsnNode instruction) {
		return instruction instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == 0;
	}

	private static boolean isInside(MethodNode method, Statement statement, LabelNode label) {
		var index = method.instructions.indexOf(label);
		return index > statement.first() && index < statement.last();
	}

	private static MethodNode initializer(ClassNode owner, MethodNode method, AbstractInsnNode[] instructions,
			Statement statement, boolean isStatic) {
		var assigned = (FieldInsnNode) instructions[statement.last()];
		var descriptor = (isStatic ? "()" : "(L" + owner.name + ";)") + assigned.desc;
		var initializer = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, NAME_PREFIX + assigned.name,
				descriptor, null, null);
		var firstOfTheValue = isStatic ? statement.first() : statement.first() + 1;
		var firstCopied = firstOfTheValue;
		while (firstCopied > 0 && instructions[firstCopied - 1].getOpcode() < 0) {
			firstCopied--;
		}
		var labels = new HashMap<LabelNode, LabelNode>();
		for (var index = firstCopied; index < statement.last(); index++) {
			if (instructions[index] instanceof LabelNode label) {
				labels.put(label, new LabelNode());
			}
		}
		for (var index = firstCopied; index < statement.last(); index++) {
			var instruction = instructions[index];
			if (instruction instanceof FrameNode frame) {
				if (index >= firstOfTheValue) {
					initializer.instructions.add(frameWithoutTheConstructorState(owner, frame, labels, isStatic));
				}
			}
			else if (!(instruction instanceof LineNumberNode line) || labels.containsKey(line.start)) {
				initializer.instructions.add(instruction.clone(labels));
			}
		}
		initializer.instructions.add(new InsnNode(Type.getType(assigned.desc).getOpcode(Opcodes.IRETURN)));
		initializer.maxStack = method.maxStack;
		initializer.maxLocals = isStatic ? 0 : 1;
		return initializer;
	}

	private static FrameNode frameWithoutTheConstructorState(ClassNode owner, FrameNode frame,
			Map<LabelNode, LabelNode> labels, boolean isStatic) {
		var locals = isStatic ? new Object[0] : new Object[] { owner.name };
		var stack = new ArrayList<Object>();
		List<Object> original = frame.stack;
		for (var index = isStatic ? 0 : 1; index < original.size(); index++) {
			var entry = original.get(index);
			stack.add(entry instanceof LabelNode label ? labels.get(label) : entry);
		}
		return new FrameNode(Opcodes.F_NEW, locals.length, locals, stack.size(), stack.toArray());
	}

}
