package jhotreload;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.SwitchPoint;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class Registry {

	private static final String CLASS_DATA_NAME = "_";

	private static final ConcurrentHashMap<String, AwaitingFirstUse> AWAITING_FIRST_USE = new ConcurrentHashMap<>();

	private static final ConcurrentHashMap<Class<?>, ReloadableClass> CLASSES = new ConcurrentHashMap<>();

	private static final ConcurrentHashMap<String, ReloadableClass> CLASSES_BY_NAME = new ConcurrentHashMap<>();

	private static final Object REGISTRATION = new Object();

	private static volatile Set<String> classFilesOnDisk = Set.of();

	private static volatile SwitchPoint epoch = new SwitchPoint();

	private Registry() {
	}

	private record AwaitingFirstUse(ClassShape master, byte[] newestClassFile) {
	}

	private record Prepared(ReloadableClass reloadable, ClassVersion version) {
	}

	static synchronized void classFilesSeenOnDisk(Set<String> internalNames) {
		if (!classFilesOnDisk.containsAll(internalNames)) {
			var everSeen = new HashSet<>(classFilesOnDisk);
			everSeen.addAll(internalNames);
			classFilesOnDisk = Set.copyOf(everSeen);
		}
	}

	static boolean isReloadableName(String internalName) {
		return classFilesOnDisk.contains(internalName);
	}

	static void awaitFirstUse(ClassShape master, byte[] classFile) {
		AWAITING_FIRST_USE.put(master.internalName(), new AwaitingFirstUse(master, classFile));
	}

	static void register(MethodHandles.Lookup lookup) {
		var type = lookup.lookupClass();
		var internalName = type.getName().replace('.', '/');
		synchronized (REGISTRATION) {
			if (CLASSES.containsKey(type)) {
				return;
			}
			var awaiting = AWAITING_FIRST_USE.remove(internalName);
			if (awaiting == null) {
				throw new IllegalStateException(
						type.getName() + " registered without having been rewritten on load");
			}
			try {
				var reloadable = new ReloadableClass(lookup, awaiting.master());
				reloadable.publish(reloadable.define(awaiting.newestClassFile()));
				CLASSES.put(type, reloadable);
				CLASSES_BY_NAME.put(internalName, reloadable);
			}
			catch (ReflectiveOperationException failure) {
				throw new IllegalStateException("Could not define version 0 of " + type.getName(), failure);
			}
		}
	}

	static void registerLoaded(Class<?> type, ClassShape master, byte[] classFile, boolean constructorsStayAsLoaded)
			throws ReflectiveOperationException {
		var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
		var reloadable = ReloadableClass.loadedBeforeTheAgent(lookup, master, constructorsStayAsLoaded);
		reloadable.publish(reloadable.define(classFile));
		CLASSES.put(type, reloadable);
		CLASSES_BY_NAME.put(master.internalName(), reloadable);
	}

	static boolean isRegistered(Class<?> type) {
		return CLASSES.containsKey(type);
	}

	static void forget(Class<?> type) {
		if (CLASSES.remove(type) != null) {
			CLASSES_BY_NAME.remove(type.getName().replace('.', '/'));
		}
	}

	static Optional<ReloadableClass> find(Class<?> type) {
		var registered = CLASSES.get(type);
		if (registered != null || !AWAITING_FIRST_USE.containsKey(type.getName().replace('.', '/'))) {
			return Optional.ofNullable(registered);
		}
		try {
			register(MethodHandles.privateLookupIn(type, MethodHandles.lookup()));
		}
		catch (IllegalAccessException closedToTheAgent) {
			initialize(type);
		}
		return Optional.ofNullable(CLASSES.get(type));
	}

	static ReloadableClass require(Class<?> type) {
		return find(type)
			.orElseThrow(() -> new IllegalStateException(type.getName() + " is not a reloadable class"));
	}

	static List<Class<?>> superclassesThenInterfacesOf(Class<?> type) {
		var ordered = new LinkedHashSet<Class<?>>();
		for (var current = type; current != null; current = current.getSuperclass()) {
			ordered.add(current);
		}
		var interfaces = new LinkedHashSet<Class<?>>();
		var unexplored = new ArrayDeque<Class<?>>(ordered);
		while (!unexplored.isEmpty()) {
			for (var implemented : unexplored.remove().getInterfaces()) {
				if (interfaces.add(implemented)) {
					unexplored.add(implemented);
				}
			}
		}
		while (!interfaces.isEmpty()) {
			var mostSpecific = interfaceThatNoOtherExtends(interfaces);
			interfaces.remove(mostSpecific);
			ordered.add(mostSpecific);
		}
		return List.copyOf(ordered);
	}

	static ReloadableClass of(MethodHandles.Lookup caller) throws IllegalAccessException {
		if (caller.lookupClass().isHidden()) {
			return MethodHandles.classData(caller, CLASS_DATA_NAME, ReloadableClass.class);
		}
		return require(caller.lookupClass());
	}

	private static Class<?> interfaceThatNoOtherExtends(Set<Class<?>> interfaces) {
		for (var candidate : interfaces) {
			var isExtendedByAnother = false;
			for (var other : interfaces) {
				isExtendedByAnother |= other != candidate && candidate.isAssignableFrom(other);
			}
			if (!isExtendedByAnother) {
				return candidate;
			}
		}
		throw new IllegalStateException("Interfaces cannot extend each other in a cycle: " + interfaces);
	}

	static SwitchPoint epoch() {
		return epoch;
	}

	static void initialize(Class<?> type) {
		try {
			Class.forName(type.getName(), true, type.getClassLoader());
		}
		catch (ClassNotFoundException missing) {
			throw new NoClassDefFoundError(type.getName());
		}
	}

	static Optional<ReloadableClass> classThatAddedMethod(Class<?> from, MemberKey key) {
		for (var current : superclassesThenInterfacesOf(from)) {
			var reloadable = find(current).orElse(null);
			if (reloadable == null) {
				if (Reflected.declaresMethod(current, key)) {
					return Optional.empty();
				}
			}
			else if (reloadable.current().shape().methods().containsKey(key)) {
				return reloadable.master().methods().containsKey(key) ? Optional.empty() : Optional.of(reloadable);
			}
		}
		return Optional.empty();
	}

	static Optional<ReloadableClass> classThatAddedField(Class<?> from, MemberKey key) {
		for (var current : superclassesThenInterfacesOf(from)) {
			var reloadable = find(current).orElse(null);
			if (reloadable == null) {
				if (Reflected.declaresField(current, key)) {
					return Optional.empty();
				}
			}
			else if (reloadable.current().shape().fields().containsKey(key)) {
				return reloadable.master().fields().containsKey(key) ? Optional.empty() : Optional.of(reloadable);
			}
		}
		return Optional.empty();
	}

	static synchronized List<ReloadOutcome> reload(List<byte[]> classFiles) {
		var outcomes = new ArrayList<ReloadOutcome>();
		var prepared = new ArrayList<Prepared>();
		var refused = false;
		for (var classFile : classFiles) {
			var shape = ClassShape.of(ClassFiles.read(classFile));
			var awaiting = AWAITING_FIRST_USE.computeIfPresent(shape.internalName(),
					(name, existing) -> new AwaitingFirstUse(existing.master(), classFile));
			var reloadable = CLASSES_BY_NAME.get(shape.internalName());
			if (awaiting != null) {
				outcomes.add(outcome(shape, ReloadOutcome.Status.USED_ON_FIRST_USE, ""));
			}
			else if (reloadable == null) {
				outcomes.add(outcome(shape, ReloadOutcome.Status.NOT_LOADED_YET, ""));
			}
			else if (reloadable.current().wasCompiledFrom(classFile)) {
				outcomes.add(outcome(shape, ReloadOutcome.Status.UNCHANGED, ""));
			}
			else {
				var reason = shape.reasonItCannotReplace(reloadable.master())
					.or(() -> reloadable.reasonItsConstructorsCannotChangeTo(shape));
				if (reason.isPresent()) {
					outcomes.add(outcome(shape, ReloadOutcome.Status.REFUSED, "needs restart: " + reason.get()));
					refused = true;
				}
				else {
					refused |= !prepare(reloadable, classFile, shape, prepared, outcomes);
				}
			}
		}
		if (refused) {
			return heldBack(outcomes);
		}
		publish(prepared);
		return outcomes;
	}

	private static boolean prepare(ReloadableClass reloadable, byte[] classFile, ClassShape shape,
			List<Prepared> prepared, List<ReloadOutcome> outcomes) {
		var previous = reloadable.current();
		try {
			var version = reloadable.define(classFile);
			prepared.add(new Prepared(reloadable, version));
			outcomes.add(outcome(shape, ReloadOutcome.Status.RELOADED,
					"v" + version.number() + " " + shape.differencesFrom(previous.shape())));
			return true;
		}
		catch (LinkageError | ReflectiveOperationException | RuntimeException failure) {
			outcomes.add(outcome(shape, ReloadOutcome.Status.REFUSED, failure.toString()));
			return false;
		}
	}

	private static void publish(List<Prepared> prepared) {
		if (prepared.isEmpty()) {
			return;
		}
		for (var each : prepared) {
			each.reloadable().publish(each.version());
		}
		var retired = epoch;
		epoch = new SwitchPoint();
		SwitchPoint.invalidateAll(new SwitchPoint[] { retired });
	}

	private static List<ReloadOutcome> heldBack(List<ReloadOutcome> outcomes) {
		return outcomes.stream()
			.map(outcome -> outcome.status() == ReloadOutcome.Status.RELOADED ? new ReloadOutcome(outcome.className(),
					ReloadOutcome.Status.HELD_BACK, "another class in the same change was refused") : outcome)
			.toList();
	}

	private static ReloadOutcome outcome(ClassShape shape, ReloadOutcome.Status status, String detail) {
		return new ReloadOutcome(shape.className(), status, detail);
	}

}
