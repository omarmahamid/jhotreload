package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayDeque;
import java.util.ArrayList;

final class CurrentConstructors {

	static final MethodHandle INSTANTIATE;

	static {
		try {
			INSTANTIATE = MethodHandles.lookup()
				.findStatic(CurrentConstructors.class, "instantiate",
						MethodType.methodType(Object.class, ReloadableClass.class, String.class, Object[].class));
		}
		catch (ReflectiveOperationException failure) {
			throw new ExceptionInInitializerError(failure);
		}
	}

	private CurrentConstructors() {
	}

	private record Body(MethodHandle code, Object[] arguments) {
	}

	private record PendingAssignment(ReloadableClass declaring, Delegation.EarlyAssignment assignment) {
	}

	static Object instantiate(ReloadableClass type, String descriptor, Object[] arguments) throws Throwable {
		var bodiesInnermostFirst = new ArrayDeque<Body>();
		var assignments = new ArrayList<PendingAssignment>();
		Class<?> declaring = type.type();
		var declaredDescriptor = descriptor;
		var declaredArguments = arguments;
		while (true) {
			var reloadable = Registry.find(declaring).orElse(null);
			if (reloadable == null || reloadable.constructorsStayAsLoaded()) {
				break;
			}
			var version = reloadable.current();
			var delegation = new Delegation();
			invoke(code(reloadable, version, ConstructorSplit.DELEGATION, declaredDescriptor), delegation,
					declaredArguments);
			bodiesInnermostFirst.addFirst(new Body(code(reloadable, version, ConstructorSplit.BODY, declaredDescriptor),
					delegation.argumentsForTheBody()));
			for (var assignment : delegation.earlyAssignments()) {
				assignments.add(new PendingAssignment(reloadable, assignment));
			}
			declaring = delegation.target();
			declaredDescriptor = delegation.descriptor();
			declaredArguments = delegation.arguments();
		}
		var instance = builtByLoadedConstructor(type.type(), declaring, declaredDescriptor, declaredArguments);
		for (var pending : assignments) {
			var assignment = pending.assignment();
			var field = new MemberKey(assignment.field(), assignment.type().descriptorString());
			Linkers.instanceFieldSetter(pending.declaring(), field, assignment.type())
				.invoke(instance, assignment.value());
		}
		for (var body : bodiesInnermostFirst) {
			invoke(body.code(), instance, body.arguments());
		}
		return instance;
	}

	private static MethodHandle code(ReloadableClass reloadable, ClassVersion version, String name,
			String constructorDescriptor) {
		return version.body(new MemberKey(name, constructorDescriptor))
			.orElseThrow(() -> new NoSuchMethodError(reloadable.type().getName() + ".<init>" + constructorDescriptor
					+ " is not declared by version " + version.number()));
	}

	private static void invoke(MethodHandle code, Object first, Object[] rest) throws Throwable {
		var arguments = new Object[rest.length + 1];
		arguments[0] = first;
		System.arraycopy(rest, 0, arguments, 1, rest.length);
		code.invokeWithArguments(arguments);
	}

	private static Object builtByLoadedConstructor(Class<?> type, Class<?> declaring, String descriptor,
			Object[] arguments) throws Throwable {
		var parameterTypes = MethodType.fromMethodDescriptorString(descriptor, declaring.getClassLoader())
			.parameterArray();
		Constructor<?> loaded;
		try {
			loaded = declaring.getDeclaredConstructor(parameterTypes);
		}
		catch (NoSuchMethodException missing) {
			throw new NoSuchMethodError(declaring.getName() + ".<init>" + descriptor);
		}
		var constructor = declaring == type ? loaded : SuperclassConstruction.of(type, loaded);
		constructor.setAccessible(true);
		try {
			return constructor.newInstance(arguments);
		}
		catch (InvocationTargetException thrown) {
			throw thrown.getCause();
		}
	}

}
