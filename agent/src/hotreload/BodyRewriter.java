package hotreload;

import java.util.Map;
import java.util.Set;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.Attribute;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.TypePath;

final class BodyRewriter extends MethodVisitor {

	private static final String CONSTRUCTOR = "<init>";

	private final String owner;

	private final String handleHostName;

	private final Map<MemberKey, VersionMethod> versionMethods;

	private final Set<MemberKey> privateMethods;

	private final Set<MemberKey> methodsReachedThroughHandles;

	BodyRewriter(MethodVisitor delegate, String owner, String handleHostName,
			Map<MemberKey, VersionMethod> versionMethods, Set<MemberKey> privateMethods,
			Set<MemberKey> methodsReachedThroughHandles) {
		super(Opcodes.ASM9, delegate);
		this.owner = owner;
		this.handleHostName = handleHostName;
		this.versionMethods = versionMethods;
		this.privateMethods = privateMethods;
		this.methodsReachedThroughHandles = methodsReachedThroughHandles;
	}

	@Override
	public void visitFieldInsn(int opcode, String fieldOwner, String name, String descriptor) {
		if (!Registry.isReloadableName(fieldOwner)) {
			super.visitFieldInsn(opcode, fieldOwner, name, descriptor);
			return;
		}
		var site = switch (opcode) {
			case Opcodes.GETFIELD -> "(L" + fieldOwner + ";)" + descriptor;
			case Opcodes.PUTFIELD -> "(L" + fieldOwner + ";" + descriptor + ")V";
			case Opcodes.GETSTATIC -> "()" + descriptor;
			case Opcodes.PUTSTATIC -> "(" + descriptor + ")V";
			default -> throw new IllegalArgumentException("Unsupported field opcode " + opcode);
		};
		super.visitInvokeDynamicInsn(name, site, Bootstraps.FIELD, Type.getObjectType(fieldOwner), opcode);
	}

	@Override
	public void visitMethodInsn(int opcode, String methodOwner, String name, String descriptor, boolean isInterface) {
		var isConstructorCall = CONSTRUCTOR.equals(name);
		var isSpecialCall = opcode == Opcodes.INVOKESPECIAL && !isConstructorCall;
		var targetsReloadableClass = !isConstructorCall && !isInterface && opcode != Opcodes.INVOKEINTERFACE
				&& methodOwner.charAt(0) != '[' && Registry.isReloadableName(methodOwner);
		if (!isSpecialCall && !targetsReloadableClass) {
			super.visitMethodInsn(opcode, methodOwner, name, descriptor, isInterface);
			return;
		}
		var receiver = isSpecialCall ? this.owner : methodOwner;
		var site = opcode == Opcodes.INVOKESTATIC ? descriptor : "(L" + receiver + ";" + descriptor.substring(1);
		super.visitInvokeDynamicInsn(name, site, Bootstraps.INVOKE, Type.getObjectType(methodOwner), opcode);
	}

	@Override
	public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... arguments) {
		var rewritten = new Object[arguments.length];
		for (var index = 0; index < arguments.length; index++) {
			rewritten[index] = arguments[index] instanceof Handle handle ? pointedAtThisVersion(handle)
					: arguments[index];
		}
		super.visitInvokeDynamicInsn(name, descriptor, bootstrap, rewritten);
	}

	private Handle pointedAtThisVersion(Handle handle) {
		var key = new MemberKey(handle.getName(), handle.getDesc());
		var invokesMethod = handle.getTag() == Opcodes.H_INVOKESTATIC || handle.getTag() == Opcodes.H_INVOKESPECIAL
				|| handle.getTag() == Opcodes.H_INVOKEVIRTUAL;
		var isOwnPrivateMethod = handle.getOwner().equals(this.owner) && this.privateMethods.contains(key);
		var versionMethod = this.versionMethods.get(key);
		if (!invokesMethod || !isOwnPrivateMethod || versionMethod == null) {
			return handle;
		}
		this.methodsReachedThroughHandles.add(key);
		return new Handle(Opcodes.H_INVOKESTATIC, this.handleHostName, versionMethod.name(),
				versionMethod.descriptor(), false);
	}

	@Override
	public void visitParameter(String name, int access) {
	}

	@Override
	public AnnotationVisitor visitAnnotationDefault() {
		return null;
	}

	@Override
	public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
		return null;
	}

	@Override
	public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
		return null;
	}

	@Override
	public void visitAnnotableParameterCount(int parameterCount, boolean visible) {
	}

	@Override
	public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) {
		return null;
	}

	@Override
	public void visitAttribute(Attribute attribute) {
	}

	@Override
	public AnnotationVisitor visitInsnAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
		return null;
	}

	@Override
	public AnnotationVisitor visitTryCatchAnnotation(int typeRef, TypePath typePath, String descriptor,
			boolean visible) {
		return null;
	}

	@Override
	public AnnotationVisitor visitLocalVariableAnnotation(int typeRef, TypePath typePath, Label[] start, Label[] end,
			int[] index, String descriptor, boolean visible) {
		return null;
	}

}
