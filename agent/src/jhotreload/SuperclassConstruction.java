package jhotreload;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

final class SuperclassConstruction {

	private static final String FACTORY_TYPE = "sun.reflect.ReflectionFactory";

	private SuperclassConstruction() {
	}

	private static final class Factory {

		private static final Object INSTANCE;

		private static final Method NEW_CONSTRUCTOR;

		static {
			try {
				var factoryType = Class.forName(FACTORY_TYPE);
				INSTANCE = factoryType.getMethod("getReflectionFactory").invoke(null);
				NEW_CONSTRUCTOR = factoryType.getMethod("newConstructorForSerialization", Class.class,
						Constructor.class);
			}
			catch (ReflectiveOperationException failure) {
				throw new ExceptionInInitializerError(failure);
			}
		}

	}

	static Constructor<?> of(Class<?> type, Constructor<?> superclassConstructor) {
		try {
			return (Constructor<?>) Factory.NEW_CONSTRUCTOR.invoke(Factory.INSTANCE, type, superclassConstructor);
		}
		catch (ReflectiveOperationException | LinkageError failure) {
			var error = new LinkageError("This JDK cannot build " + type.getName() + " through "
					+ superclassConstructor + ", a constructor that changed since it was loaded needs a restart here");
			error.initCause(failure);
			throw error;
		}
	}

}
