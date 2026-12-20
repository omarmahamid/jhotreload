package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

final class SideFields {

	private static final Object NULL = new Object();

	private static final MethodHandle READ;

	private static final MethodHandle WRITE;

	private static final MethodHandle READ_STATIC;

	private static final MethodHandle WRITE_STATIC;

	static {
		try {
			var lookup = MethodHandles.lookup();
			READ = lookup.findStatic(SideFields.class, "read", MethodType.methodType(Object.class,
					ReloadableClass.class, MemberKey.class, Object.class, MethodHandle.class, Object.class));
			WRITE = lookup.findStatic(SideFields.class, "write",
					MethodType.methodType(void.class, ReloadableClass.class, MemberKey.class, Object.class, Object.class));
			READ_STATIC = lookup.findStatic(SideFields.class, "readStatic", MethodType.methodType(Object.class,
					ReloadableClass.class, MemberKey.class, Object.class, MethodHandle.class));
			WRITE_STATIC = lookup.findStatic(SideFields.class, "writeStatic",
					MethodType.methodType(void.class, ReloadableClass.class, MemberKey.class, Object.class));
		}
		catch (ReflectiveOperationException failure) {
			throw new ExceptionInInitializerError(failure);
		}
	}

	private SideFields() {
	}

	static MethodHandle reader(ReloadableClass declaring, MemberKey key, Class<?> fieldType) {
		var initializer = declaring.current()
			.initializerOfField(key)
			.map(found -> found.asType(MethodType.methodType(Object.class, Object.class)))
			.orElse(null);
		return MethodHandles.insertArguments(READ, 0, declaring, key, valueOfAnUnassignedField(fieldType), initializer);
	}

	static MethodHandle writer(ReloadableClass declaring, MemberKey key) {
		return MethodHandles.insertArguments(WRITE, 0, declaring, key);
	}

	static MethodHandle staticReader(ReloadableClass declaring, MemberKey key, Class<?> fieldType) {
		var initializer = declaring.current()
			.initializerOfField(key)
			.map(found -> found.asType(MethodType.methodType(Object.class)))
			.orElse(null);
		return MethodHandles.insertArguments(READ_STATIC, 0, declaring, key, valueOfAnUnassignedField(fieldType),
				initializer);
	}

	static MethodHandle staticWriter(ReloadableClass declaring, MemberKey key) {
		return MethodHandles.insertArguments(WRITE_STATIC, 0, declaring, key);
	}

	static Object read(ReloadableClass declaring, MemberKey key, Object unassigned, MethodHandle initializer,
			Object instance) throws Throwable {
		var values = declaring.sideFieldsOf(Objects.requireNonNull(instance));
		var value = values == null ? null : values.get(key);
		if (value != null) {
			return value == NULL ? null : value;
		}
		if (initializer == null) {
			return unassigned;
		}
		return assignedOnce(declaring.sideFieldsCreatedFor(instance), key, initializer.invoke(instance));
	}

	static void write(ReloadableClass declaring, MemberKey key, Object instance, Object value) {
		declaring.sideFieldsCreatedFor(Objects.requireNonNull(instance)).put(key, value == null ? NULL : value);
	}

	static Object readStatic(ReloadableClass declaring, MemberKey key, Object unassigned, MethodHandle initializer)
			throws Throwable {
		var value = declaring.staticSideFields().get(key);
		if (value != null) {
			return value == NULL ? null : value;
		}
		if (initializer == null) {
			return unassigned;
		}
		return assignedOnce(declaring.staticSideFields(), key, initializer.invoke());
	}

	static void writeStatic(ReloadableClass declaring, MemberKey key, Object value) {
		declaring.staticSideFields().put(key, value == null ? NULL : value);
	}

	private static Object assignedOnce(ConcurrentHashMap<MemberKey, Object> values, MemberKey key, Object initial) {
		var assignedMeanwhile = values.putIfAbsent(key, initial == null ? NULL : initial);
		if (assignedMeanwhile == null) {
			return initial;
		}
		return assignedMeanwhile == NULL ? null : assignedMeanwhile;
	}

	private static Object valueOfAnUnassignedField(Class<?> fieldType) {
		return fieldType.isPrimitive() ? Array.get(Array.newInstance(fieldType, 1), 0) : null;
	}

}
