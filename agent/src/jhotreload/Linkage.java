package jhotreload;

import java.lang.invoke.MethodHandle;

final class Linkage {

	private Linkage() {
	}

	interface Resolution {

		MethodHandle resolve() throws ReflectiveOperationException;

	}

	static MethodHandle resolve(Resolution resolution) {
		try {
			return resolution.resolve();
		}
		catch (NoSuchMethodException missing) {
			throw withCause(new NoSuchMethodError(missing.getMessage()), missing);
		}
		catch (NoSuchFieldException missing) {
			throw withCause(new NoSuchFieldError(missing.getMessage()), missing);
		}
		catch (IllegalAccessException denied) {
			throw withCause(new IllegalAccessError(denied.getMessage()), denied);
		}
		catch (ReflectiveOperationException failure) {
			throw withCause(new LinkageError(failure.getMessage()), failure);
		}
	}

	private static LinkageError withCause(LinkageError error, Exception cause) {
		error.initCause(cause);
		return error;
	}

}
