package jhotreload;

import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;

final class Reflected {

	private Reflected() {
	}

	static boolean declaresMethod(Class<?> type, MemberKey key) {
		for (var method : type.getDeclaredMethods()) {
			if (method.getName().equals(key.name()) && MethodType
				.methodType(method.getReturnType(), method.getParameterTypes())
				.toMethodDescriptorString()
				.equals(key.descriptor())) {
				return true;
			}
		}
		return false;
	}

	static boolean implementsMethod(Class<?> type, MemberKey key) {
		for (var method : type.getDeclaredMethods()) {
			if (!Modifier.isAbstract(method.getModifiers()) && method.getName().equals(key.name()) && MethodType
				.methodType(method.getReturnType(), method.getParameterTypes())
				.toMethodDescriptorString()
				.equals(key.descriptor())) {
				return true;
			}
		}
		return false;
	}

	static boolean declaresField(Class<?> type, MemberKey key) {
		for (var field : type.getDeclaredFields()) {
			if (field.getName().equals(key.name()) && field.getType().descriptorString().equals(key.descriptor())) {
				return true;
			}
		}
		return false;
	}

}
