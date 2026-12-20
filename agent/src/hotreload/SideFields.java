package hotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.util.Objects;

final class SideFields {

	private static final Object NULL = new Object();

	private static final MethodHandle READ;

	private static final MethodHandle WRITE;

	private static final MethodHandle READ_STATIC;

	private static final MethodHandle WRITE_STATIC;

	static {
		try {
			var lookup = MethodHandles.lookup();
			READ = lookup.findStatic(SideFields.class, "read",
					MethodType.methodType(Object.class, ReloadableClass.class, MemberKey.class, Object.class, Object.class));
			WRITE = lookup.findStatic(SideFields.class, "write",
					MethodType.methodType(void.class, ReloadableClass.class, MemberKey.class, Object.class, Object.class));
			READ_STATIC = lookup.findStatic(SideFields.class, "readStatic",
					MethodType.methodType(Object.class, ReloadableClass.class, MemberKey.class, Object.class));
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
		return MethodHandles.insertArguments(READ, 0, declaring, key, valueOfAnUnassignedField(fieldType));
	}

	static MethodHandle writer(ReloadableClass declaring, MemberKey key) {
		return MethodHandles.insertArguments(WRITE, 0, declaring, key);
	}

	static MethodHandle staticReader(ReloadableClass declaring, MemberKey key, Class<?> fieldType) {
		return MethodHandles.insertArguments(READ_STATIC, 0, declaring, key, valueOfAnUnassignedField(fieldType));
	}

	static MethodHandle staticWriter(ReloadableClass declaring, MemberKey key) {
		return MethodHandles.insertArguments(WRITE_STATIC, 0, declaring, key);
	}

	static Object read(ReloadableClass declaring, MemberKey key, Object unassigned, Object instance) {
		var values = declaring.sideFieldsOf(Objects.requireNonNull(instance));
		return values == null ? unassigned : stored(values.get(key), unassigned);
	}

	static void write(ReloadableClass declaring, MemberKey key, Object instance, Object value) {
		declaring.sideFieldsCreatedFor(Objects.requireNonNull(instance)).put(key, value == null ? NULL : value);
	}

	static Object readStatic(ReloadableClass declaring, MemberKey key, Object unassigned) {
		return stored(declaring.staticSideFields().get(key), unassigned);
	}

	static void writeStatic(ReloadableClass declaring, MemberKey key, Object value) {
		declaring.staticSideFields().put(key, value == null ? NULL : value);
	}

	private static Object stored(Object value, Object unassigned) {
		if (value == null) {
			return unassigned;
		}
		return value == NULL ? null : value;
	}

	private static Object valueOfAnUnassignedField(Class<?> fieldType) {
		return fieldType.isPrimitive() ? Array.get(Array.newInstance(fieldType, 1), 0) : null;
	}

}
