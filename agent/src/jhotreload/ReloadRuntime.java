package jhotreload;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public final class ReloadRuntime {

	private ReloadRuntime() {
	}

	public static void register(MethodHandles.Lookup lookup) {
		Registry.register(lookup);
	}

	public static CallSite master(MethodHandles.Lookup caller, String name, MethodType type, int access) {
		return new RelinkingSite(type, Linkers.master(caller.lookupClass(), name, type, access));
	}

	public static CallSite invoke(MethodHandles.Lookup caller, String name, MethodType type, Class<?> owner,
			int opcode) throws IllegalAccessException {
		return new RelinkingSite(type, Linkers.invocation(Registry.of(caller), owner, name, type, opcode));
	}

	public static CallSite field(MethodHandles.Lookup caller, String name, MethodType type, Class<?> owner,
			int opcode) throws IllegalAccessException {
		return new RelinkingSite(type, Linkers.field(Registry.of(caller), owner, name, type, opcode));
	}

	public static CallSite instantiate(MethodHandles.Lookup caller, String name, MethodType type)
			throws IllegalAccessException {
		return new RelinkingSite(type, Linkers.instantiation(Registry.of(caller), type));
	}

	public static CallSite earlyAssignment(MethodHandles.Lookup caller, String field, MethodType type) {
		var assign = MethodHandles.insertArguments(Delegation.ASSIGN_BEFORE_DELEGATING, 1, field,
				type.parameterType(1));
		return new ConstantCallSite(assign.asType(type));
	}

	public static CallSite delegation(MethodHandles.Lookup caller, String name, MethodType type, Class<?> target,
			String descriptor) {
		var delegate = MethodHandles.insertArguments(Delegation.DELEGATE_TO, 1, target, descriptor);
		return new ConstantCallSite(
				delegate.asCollector(Object[].class, type.parameterCount() - 1).asType(type));
	}

	public static CallSite argumentsForTheBody(MethodHandles.Lookup caller, String name, MethodType type) {
		return new ConstantCallSite(Delegation.KEEP_ARGUMENTS_FOR_THE_BODY
			.asCollector(Object[].class, type.parameterCount() - 1)
			.asType(type));
	}

	public static CallSite versionBody(MethodHandles.Lookup caller, String name, MethodType type, Class<?> owner,
			int version, String methodName, String methodDescriptor) {
		var key = new MemberKey(methodName, methodDescriptor);
		var body = Registry.require(owner)
			.definedVersion(version)
			.body(key)
			.orElseThrow(() -> new NoSuchMethodError(owner.getName() + "." + key + " has no body in version " + version));
		return new ConstantCallSite(body.asType(type));
	}

}
