package jhotreload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

final class VersionWriter {

	private static final int WITHOUT_BODY = Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;

	private static final int VERSION_CLASS_ACCESS = Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER
			| Opcodes.ACC_SYNTHETIC;

	private static final String NAME_COLLISION_SUFFIX = "$static";

	private static final String HANDLE_HOST_SUFFIX = "$handles";

	private static final int FIRST_JDK_VERIFIED_TO_BIND_LAMBDAS_TO_HIDDEN_CLASSES = 25;

	private VersionWriter() {
	}

	record Written(byte[] classFile, Map<MemberKey, VersionMethod> methods,
			Map<MemberKey, VersionMethod> fieldInitializers, Optional<byte[]> handleHost) {
	}

	static Written write(ClassNode original, int number) {
		var versionName = original.name + "$$v" + number;
		var lambdasBindToHiddenClasses = Runtime.version()
			.feature() >= FIRST_JDK_VERIFIED_TO_BIND_LAMBDAS_TO_HIDDEN_CLASSES;
		var handleHostName = lambdasBindToHiddenClasses ? versionName : versionName + HANDLE_HOST_SUFFIX;
		var methods = versionMethods(original);
		var privateMethods = privateMethods(original);
		var reachedThroughHandles = new LinkedHashSet<MemberKey>();
		var writer = new ClassWriter(0);
		writer.visit(original.version, VERSION_CLASS_ACCESS, versionName, null, "java/lang/Object", null);
		writer.visitSource(original.sourceFile, null);
		var fieldInitializers = new LinkedHashMap<MemberKey, VersionMethod>();
		var bodies = new ArrayList<MethodNode>();
		for (var initializer : FieldInitializers.of(original).entrySet()) {
			fieldInitializers.put(initializer.getKey(),
					new VersionMethod(initializer.getValue().name, initializer.getValue().desc));
			bodies.add(initializer.getValue());
		}
		for (var method : original.methods) {
			if (ConstructorSplit.CONSTRUCTOR.equals(method.name)) {
				bodies.add(ConstructorSplit.detachBody(original, method));
				bodies.add(ConstructorSplit.turnedIntoItsDelegation(original, method));
			}
			else {
				var target = methods.get(new MemberKey(method.name, method.desc));
				if (target != null) {
					method.name = target.name();
					method.desc = target.descriptor();
					bodies.add(method);
				}
			}
		}
		for (var body : bodies) {
			Instantiations.routeThroughTheCurrentConstructors(body);
			var visitor = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body.name, body.desc, null,
					body.exceptions.toArray(String[]::new));
			body.accept(new BodyRewriter(visitor, original.name, handleHostName, methods, privateMethods,
					reachedThroughHandles));
		}
		writer.visitEnd();
		var needsNamedHost = !lambdasBindToHiddenClasses && !reachedThroughHandles.isEmpty();
		var handleHost = needsNamedHost
				? Optional.of(handleHost(original, number, handleHostName, methods, reachedThroughHandles))
				: Optional.<byte[]>empty();
		return new Written(writer.toByteArray(), methods, fieldInitializers, handleHost);
	}

	private static byte[] handleHost(ClassNode original, int number, String hostName,
			Map<MemberKey, VersionMethod> methods, Set<MemberKey> reachedThroughHandles) {
		var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		writer.visit(original.version, VERSION_CLASS_ACCESS, hostName, null, "java/lang/Object", null);
		for (var key : reachedThroughHandles) {
			var target = methods.get(key);
			var visitor = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
					target.name(), target.descriptor(), null, null);
			visitor.visitCode();
			var slot = 0;
			for (var argument : Type.getArgumentTypes(target.descriptor())) {
				visitor.visitVarInsn(argument.getOpcode(Opcodes.ILOAD), slot);
				slot += argument.getSize();
			}
			visitor.visitInvokeDynamicInsn(target.name(), target.descriptor(), Bootstraps.VERSION_BODY,
					Type.getObjectType(original.name), number, key.name(), key.descriptor());
			visitor.visitInsn(Type.getReturnType(target.descriptor()).getOpcode(Opcodes.IRETURN));
			visitor.visitMaxs(0, 0);
			visitor.visitEnd();
		}
		writer.visitEnd();
		return writer.toByteArray();
	}

	private static Map<MemberKey, VersionMethod> versionMethods(ClassNode original) {
		var methods = new LinkedHashMap<MemberKey, VersionMethod>();
		var taken = new HashSet<VersionMethod>();
		for (var method : original.methods) {
			if (ConstructorSplit.CONSTRUCTOR.equals(method.name)) {
				methods.put(new MemberKey(ConstructorSplit.BODY, method.desc), new VersionMethod(ConstructorSplit.BODY,
						ConstructorSplit.bodyDescriptor(original, method)));
				methods.put(new MemberKey(ConstructorSplit.DELEGATION, method.desc), new VersionMethod(
						ConstructorSplit.DELEGATION, ConstructorSplit.delegationDescriptor(method)));
			}
			else if (hasReloadableBody(method) && !isStatic(method)) {
				var instance = new VersionMethod(method.name, "(L" + original.name + ";" + method.desc.substring(1));
				methods.put(new MemberKey(method.name, method.desc), instance);
				taken.add(instance);
			}
		}
		for (var method : original.methods) {
			if (hasReloadableBody(method) && isStatic(method)) {
				var plain = new VersionMethod(method.name, method.desc);
				var chosen = taken.contains(plain) ? new VersionMethod(method.name + NAME_COLLISION_SUFFIX, method.desc)
						: plain;
				methods.put(new MemberKey(method.name, method.desc), chosen);
			}
		}
		return methods;
	}

	private static Set<MemberKey> privateMethods(ClassNode original) {
		var keys = new HashSet<MemberKey>();
		for (var method : original.methods) {
			if ((method.access & Opcodes.ACC_PRIVATE) != 0) {
				keys.add(new MemberKey(method.name, method.desc));
			}
		}
		return keys;
	}

	private static boolean hasReloadableBody(MethodNode method) {
		return !method.name.startsWith("<") && (method.access & WITHOUT_BODY) == 0;
	}

	private static boolean isStatic(MethodNode method) {
		return (method.access & Opcodes.ACC_STATIC) != 0;
	}

}
