package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;

import org.objectweb.asm.Opcodes;

final class Linkers {

	private Linkers() {
	}

	static SiteLinker master(Class<?> declaring, String name, MethodType type, int access) {
		var isStatic = Modifier.isStatic(access);
		var key = key(name, isStatic ? type : type.dropParameterTypes(0, 1));
		if (isStatic || Modifier.isPrivate(access)) {
			return receiverClass -> Linked.forEveryReceiver(declaredBody(declaring, key).asType(type));
		}
		return receiverClass -> Linked
			.forThisReceiverClassOnly(bodyForReceiver(receiverClass, declaring, key).asType(type));
	}

	static SiteLinker invocation(ReloadableClass caller, Class<?> owner, String name, MethodType type, int opcode) {
		return switch (opcode) {
			case Opcodes.INVOKESTATIC -> {
				var key = key(name, type);
				yield receiverClass -> Linked.forEveryReceiver(staticTarget(caller, owner, key).asType(type));
			}
			case Opcodes.INVOKESPECIAL -> {
				var key = key(name, type.dropParameterTypes(0, 1));
				yield receiverClass -> Linked.forEveryReceiver(specialTarget(caller, owner, key).asType(type));
			}
			case Opcodes.INVOKEVIRTUAL, Opcodes.INVOKEINTERFACE -> {
				var key = key(name, type.dropParameterTypes(0, 1));
				yield receiverClass -> virtualTarget(receiverClass, caller, owner, key, type);
			}
			default -> throw new IllegalArgumentException("Unsupported invocation opcode " + opcode);
		};
	}

	static SiteLinker field(ReloadableClass accessor, Class<?> owner, String name, MethodType type, int opcode) {
		var reads = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC;
		var fieldType = reads ? type.returnType() : type.parameterType(type.parameterCount() - 1);
		var key = new MemberKey(name, fieldType.descriptorString());
		return receiverClass -> Linked
			.forEveryReceiver(fieldTarget(accessor, owner, key, fieldType, opcode).asType(type));
	}

	static SiteLinker instantiation(ReloadableClass caller, MethodType type) {
		var descriptor = type.changeReturnType(void.class).toMethodDescriptorString();
		return receiverClass -> Linked.forEveryReceiver(constructor(caller, type.returnType(), descriptor, type));
	}

	static MethodHandle instanceFieldSetter(ReloadableClass owner, MemberKey key, Class<?> fieldType) {
		return fieldTarget(owner, owner.type(), key, fieldType, Opcodes.PUTFIELD);
	}

	private static MethodHandle constructor(ReloadableClass caller, Class<?> owner, String descriptor,
			MethodType type) {
		var reloadable = Registry.find(owner).orElse(null);
		if (reloadable == null || reloadable.constructsAsLoaded(descriptor)) {
			return Linkage.resolve(() -> caller.lookup().findConstructor(owner, type.changeReturnType(void.class)))
				.asType(type);
		}
		return MethodHandles.insertArguments(CurrentConstructors.INSTANTIATE, 0, reloadable, descriptor)
			.asCollector(Object[].class, type.parameterCount())
			.asType(type);
	}

	private static MethodHandle declaredBody(Class<?> declaring, MemberKey key) {
		var version = Registry.require(declaring).current();
		return version.body(key)
			.orElseThrow(() -> new NoSuchMethodError(
					declaring.getName() + "." + key + " is not declared by version " + version.number()));
	}

	private static MethodHandle bodyForReceiver(Class<?> receiverClass, Class<?> declaring, MemberKey key) {
		for (var current : Registry.superclassesThenInterfacesOf(receiverClass)) {
			var body = Registry.find(current).flatMap(reloadable -> reloadable.current().overridingBody(key));
			if (body.isPresent()) {
				return body.get();
			}
		}
		if (declaring.isInterface()) {
			throw new AbstractMethodError(
					declaring.getName() + "." + key + " has no implementation for " + receiverClass.getName());
		}
		var master = Registry.require(declaring);
		return Linkage.resolve(() -> master.lookup()
			.findSpecial(declaring.getSuperclass(), key.name(), methodType(key, declaring), declaring));
	}

	private static MethodHandle staticTarget(ReloadableClass caller, Class<?> owner, MemberKey key) {
		Registry.initialize(owner);
		var added = Registry.classThatAddedMethod(owner, key);
		if (added.isPresent()) {
			return declaredBody(added.get().type(), key);
		}
		return Linkage.resolve(() -> caller.lookup().findStatic(owner, key.name(), methodType(key, caller.type())));
	}

	private static MethodHandle specialTarget(ReloadableClass caller, Class<?> owner, MemberKey key) {
		for (var current : Registry.superclassesThenInterfacesOf(owner)) {
			var reloadable = Registry.find(current);
			if (reloadable.isEmpty() && Reflected.implementsMethod(current, key)) {
				break;
			}
			var body = reloadable.flatMap(found -> found.current().instanceBody(key));
			if (body.isPresent()) {
				return body.get();
			}
		}
		return Linkage.resolve(() -> caller.lookup()
			.findSpecial(owner, key.name(), methodType(key, caller.type()), caller.type()));
	}

	private static Linked virtualTarget(Class<?> receiverClass, ReloadableClass caller, Class<?> owner, MemberKey key,
			MethodType type) {
		var added = Registry.classThatAddedMethod(owner, key);
		if (added.isEmpty()) {
			return Linked.forEveryReceiver(Linkage
				.resolve(() -> caller.lookup().findVirtual(owner, key.name(), methodType(key, caller.type())))
				.asType(type));
		}
		if (added.get().current().declaresPrivateMethod(key)) {
			return Linked.forEveryReceiver(declaredBody(added.get().type(), key).asType(type));
		}
		if (receiverClass == null) {
			throw new NullPointerException("Cannot invoke " + owner.getName() + "." + key + " on a null receiver");
		}
		return Linked.forThisReceiverClassOnly(addedMethodForReceiver(receiverClass, caller, owner, key).asType(type));
	}

	private static MethodHandle addedMethodForReceiver(Class<?> receiverClass, ReloadableClass caller, Class<?> owner,
			MemberKey key) {
		for (var current : Registry.superclassesThenInterfacesOf(receiverClass)) {
			var reloadable = Registry.find(current);
			if (reloadable.isEmpty() && Reflected.declaresMethod(current, key)) {
				var declaring = current;
				return Linkage.resolve(
						() -> caller.lookup().findVirtual(declaring, key.name(), methodType(key, caller.type())));
			}
			var body = reloadable.flatMap(found -> found.current().overridingBody(key));
			if (body.isPresent()) {
				return body.get();
			}
		}
		throw new NoSuchMethodError(
				owner.getName() + "." + key + " has no implementation for " + receiverClass.getName());
	}

	private static MethodHandle fieldTarget(ReloadableClass accessor, Class<?> owner, MemberKey key,
			Class<?> fieldType, int opcode) {
		var isStatic = opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC;
		if (isStatic) {
			Registry.initialize(owner);
		}
		var added = Registry.classThatAddedField(owner, key);
		if (added.isPresent()) {
			return switch (opcode) {
				case Opcodes.GETFIELD -> SideFields.reader(added.get(), key, fieldType);
				case Opcodes.PUTFIELD -> SideFields.writer(added.get(), key);
				case Opcodes.GETSTATIC -> SideFields.staticReader(added.get(), key, fieldType);
				default -> SideFields.staticWriter(added.get(), key);
			};
		}
		var lookup = accessor.lookup();
		return Linkage.resolve(() -> switch (opcode) {
			case Opcodes.GETFIELD -> lookup.findGetter(owner, key.name(), fieldType);
			case Opcodes.PUTFIELD -> instanceSetter(lookup, owner, key, fieldType);
			case Opcodes.GETSTATIC -> lookup.findStaticGetter(owner, key.name(), fieldType);
			default -> lookup.findStaticSetter(owner, key.name(), fieldType);
		});
	}

	private static MethodHandle instanceSetter(MethodHandles.Lookup lookup, Class<?> owner, MemberKey key,
			Class<?> fieldType) throws ReflectiveOperationException {
		try {
			return lookup.findSetter(owner, key.name(), fieldType);
		}
		catch (IllegalAccessException declaredFinal) {
			for (var declaring = owner; declaring != null; declaring = declaring.getSuperclass()) {
				if (Reflected.declaresField(declaring, key)) {
					var field = declaring.getDeclaredField(key.name());
					field.setAccessible(true);
					return lookup.unreflectSetter(field);
				}
			}
			throw declaredFinal;
		}
	}

	private static MemberKey key(String name, MethodType type) {
		return new MemberKey(name, type.toMethodDescriptorString());
	}

	private static MethodType methodType(MemberKey key, Class<?> resolvedFrom) {
		return MethodType.fromMethodDescriptorString(key.descriptor(), resolvedFrom.getClassLoader());
	}

}
