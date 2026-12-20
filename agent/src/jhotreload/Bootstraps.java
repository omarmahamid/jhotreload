package jhotreload;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;

final class Bootstraps {

	static final String RUNTIME = "jhotreload/ReloadRuntime";

	private static final String SITE_PREFIX = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;";

	private static final String SITE_SUFFIX = ")Ljava/lang/invoke/CallSite;";

	static final Handle MASTER = bootstrap("master", "I");

	static final Handle INVOKE = bootstrap("invoke", "Ljava/lang/Class;I");

	static final Handle FIELD = bootstrap("field", "Ljava/lang/Class;I");

	static final Handle VERSION_BODY = bootstrap("versionBody", "Ljava/lang/Class;ILjava/lang/String;Ljava/lang/String;");

	static final Handle INSTANTIATE = bootstrap("instantiate", "");

	static final Handle EARLY_ASSIGNMENT = bootstrap("earlyAssignment", "");

	static final Handle ARGUMENTS_FOR_THE_BODY = bootstrap("argumentsForTheBody", "");

	static final Handle DELEGATION = bootstrap("delegation", "Ljava/lang/Class;Ljava/lang/String;");

	private Bootstraps() {
	}

	private static Handle bootstrap(String name, String staticArguments) {
		return new Handle(Opcodes.H_INVOKESTATIC, RUNTIME, name, SITE_PREFIX + staticArguments + SITE_SUFFIX, false);
	}

}
