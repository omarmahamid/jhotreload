package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class ClassVersion {

	private final int number;

	private final byte[] classFile;

	private final ClassShape shape;

	private final MethodHandles.Lookup versionClass;

	private final Map<MemberKey, VersionMethod> methods;

	private final Map<MemberKey, VersionMethod> fieldInitializers;

	private final ConcurrentHashMap<MemberKey, MethodHandle> bodies = new ConcurrentHashMap<>();

	ClassVersion(int number, byte[] classFile, ClassShape shape, MethodHandles.Lookup versionClass,
			Map<MemberKey, VersionMethod> methods, Map<MemberKey, VersionMethod> fieldInitializers) {
		this.number = number;
		this.classFile = classFile;
		this.shape = shape;
		this.versionClass = versionClass;
		this.methods = methods;
		this.fieldInitializers = fieldInitializers;
	}

	Optional<MethodHandle> initializerOfField(MemberKey field) {
		return Optional.ofNullable(this.fieldInitializers.get(field)).map(this::find);
	}

	int number() {
		return this.number;
	}

	ClassShape shape() {
		return this.shape;
	}

	boolean wasCompiledFrom(byte[] candidate) {
		return Arrays.equals(this.classFile, candidate);
	}

	Optional<MethodHandle> body(MemberKey key) {
		var method = this.methods.get(key);
		if (method == null) {
			return Optional.empty();
		}
		return Optional.of(this.bodies.computeIfAbsent(key, ignored -> find(method)));
	}

	Optional<MethodHandle> instanceBody(MemberKey key) {
		return isDeclaredWithout(key, Modifier.STATIC) ? body(key) : Optional.empty();
	}

	Optional<MethodHandle> overridingBody(MemberKey key) {
		return isDeclaredWithout(key, Modifier.STATIC | Modifier.PRIVATE) ? body(key) : Optional.empty();
	}

	boolean declaresPrivateMethod(MemberKey key) {
		var access = this.shape.methods().get(key);
		return access != null && Modifier.isPrivate(access);
	}

	private boolean isDeclaredWithout(MemberKey key, int excludedModifiers) {
		var access = this.shape.methods().get(key);
		return access != null && (access & excludedModifiers) == 0;
	}

	private MethodHandle find(VersionMethod method) {
		var holder = this.versionClass.lookupClass();
		return Linkage.resolve(() -> this.versionClass.findStatic(holder, method.name(),
				MethodType.fromMethodDescriptorString(method.descriptor(), holder.getClassLoader())));
	}

}
