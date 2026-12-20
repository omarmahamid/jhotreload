package jhotreload;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MutableCallSite;
import java.util.concurrent.ConcurrentHashMap;

final class RelinkingSite extends MutableCallSite {

	private static final MethodHandle RELINK_THEN_INVOKE;

	private static final MethodHandle INVOKE_OUTSIDE_THE_CACHED_RECEIVER_CLASS;

	private static final MethodHandle IS_EXACTLY;

	static {
		try {
			var lookup = MethodHandles.lookup();
			var generic = MethodType.methodType(Object.class, Object[].class);
			RELINK_THEN_INVOKE = lookup.findVirtual(RelinkingSite.class, "relinkThenInvoke", generic);
			INVOKE_OUTSIDE_THE_CACHED_RECEIVER_CLASS = lookup.findVirtual(RelinkingSite.class,
					"invokeOutsideTheCachedReceiverClass", generic);
			IS_EXACTLY = lookup.findStatic(RelinkingSite.class, "isExactly",
					MethodType.methodType(boolean.class, Class.class, Object.class));
		}
		catch (ReflectiveOperationException failure) {
			throw new ExceptionInInitializerError(failure);
		}
	}

	private final SiteLinker linker;

	private final MethodHandle relink;

	private final MethodHandle uncached;

	private volatile ConcurrentHashMap<Class<?>, MethodHandle> targetsByReceiverClass = new ConcurrentHashMap<>();

	RelinkingSite(MethodType type, SiteLinker linker) {
		super(type);
		this.linker = linker;
		this.relink = spreadOverThisSite(RELINK_THEN_INVOKE);
		this.uncached = spreadOverThisSite(INVOKE_OUTSIDE_THE_CACHED_RECEIVER_CLASS);
		setTarget(this.relink);
	}

	Object relinkThenInvoke(Object[] arguments) throws Throwable {
		var epoch = Registry.epoch();
		var receiverClass = receiverClassOf(arguments);
		var linked = this.linker.link(receiverClass);
		if (linked.holdsForEveryReceiver()) {
			setTarget(epoch.guardWithTest(linked.target(), this.relink));
		}
		else {
			var targets = new ConcurrentHashMap<Class<?>, MethodHandle>();
			targets.put(receiverClass, linked.target());
			this.targetsByReceiverClass = targets;
			var isCachedReceiverClass = IS_EXACTLY.bindTo(receiverClass)
				.asType(MethodType.methodType(boolean.class, type().parameterType(0)));
			var cached = MethodHandles.guardWithTest(isCachedReceiverClass, linked.target(), this.uncached);
			setTarget(epoch.guardWithTest(cached, this.relink));
		}
		return linked.target().invokeWithArguments(arguments);
	}

	Object invokeOutsideTheCachedReceiverClass(Object[] arguments) throws Throwable {
		var receiverClass = receiverClassOf(arguments);
		if (receiverClass == null) {
			throw new NullPointerException("Cannot invoke a method on a null receiver");
		}
		var target = this.targetsByReceiverClass.computeIfAbsent(receiverClass,
				type -> this.linker.link(type).target());
		return target.invokeWithArguments(arguments);
	}

	static boolean isExactly(Class<?> expected, Object receiver) {
		return receiver != null && receiver.getClass() == expected;
	}

	private MethodHandle spreadOverThisSite(MethodHandle generic) {
		return generic.bindTo(this).asCollector(Object[].class, type().parameterCount()).asType(type());
	}

	private static Class<?> receiverClassOf(Object[] arguments) {
		return arguments.length == 0 || arguments[0] == null ? null : arguments[0].getClass();
	}

}
