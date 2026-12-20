package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;

public final class Delegation {

	static final String INTERNAL_NAME = "jhotreload/Delegation";

	static final MethodHandle ASSIGN_BEFORE_DELEGATING;

	static final MethodHandle DELEGATE_TO;

	static final MethodHandle KEEP_ARGUMENTS_FOR_THE_BODY;

	static {
		try {
			var lookup = MethodHandles.lookup();
			ASSIGN_BEFORE_DELEGATING = lookup.findVirtual(Delegation.class, "assignBeforeDelegating",
					MethodType.methodType(void.class, String.class, Class.class, Object.class));
			DELEGATE_TO = lookup.findVirtual(Delegation.class, "delegateTo",
					MethodType.methodType(void.class, Class.class, String.class, Object[].class));
			KEEP_ARGUMENTS_FOR_THE_BODY = lookup.findVirtual(Delegation.class, "keepArgumentsForTheBody",
					MethodType.methodType(void.class, Object[].class));
		}
		catch (ReflectiveOperationException failure) {
			throw new ExceptionInInitializerError(failure);
		}
	}

	private final List<EarlyAssignment> earlyAssignments = new ArrayList<>();

	private Class<?> target;

	private String descriptor;

	private Object[] arguments;

	private Object[] argumentsForTheBody;

	Delegation() {
	}

	record EarlyAssignment(String field, Class<?> type, Object value) {
	}

	void assignBeforeDelegating(String field, Class<?> type, Object value) {
		this.earlyAssignments.add(new EarlyAssignment(field, type, value));
	}

	void delegateTo(Class<?> target, String descriptor, Object[] arguments) {
		this.target = target;
		this.descriptor = descriptor;
		this.arguments = arguments;
	}

	void keepArgumentsForTheBody(Object[] argumentsForTheBody) {
		this.argumentsForTheBody = argumentsForTheBody;
	}

	Object[] argumentsForTheBody() {
		return this.argumentsForTheBody;
	}

	List<EarlyAssignment> earlyAssignments() {
		return this.earlyAssignments;
	}

	Class<?> target() {
		return this.target;
	}

	String descriptor() {
		return this.descriptor;
	}

	Object[] arguments() {
		return this.arguments;
	}

}
