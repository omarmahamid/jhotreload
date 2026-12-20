package jhotreload;

import java.lang.invoke.MethodHandle;

record Linked(MethodHandle target, boolean holdsForEveryReceiver) {

	static Linked forEveryReceiver(MethodHandle target) {
		return new Linked(target, true);
	}

	static Linked forThisReceiverClassOnly(MethodHandle target) {
		return new Linked(target, false);
	}

}
