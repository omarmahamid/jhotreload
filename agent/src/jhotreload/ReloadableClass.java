package jhotreload;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

final class ReloadableClass {

	private final Class<?> type;

	private final MethodHandles.Lookup lookup;

	private final ClassShape master;

	private final VarHandle sideFields;

	private final ConcurrentHashMap<MemberKey, Object> staticSideFields = new ConcurrentHashMap<>();

	private final ConcurrentHashMap<Integer, ClassVersion> definedVersions = new ConcurrentHashMap<>();

	private final AtomicInteger nextVersionNumber = new AtomicInteger();

	private final DetachedSideFields detachedSideFields = new DetachedSideFields();

	private final boolean constructorsStayAsLoaded;

	private volatile ClassVersion current;

	ReloadableClass(MethodHandles.Lookup lookup, ClassShape master) throws ReflectiveOperationException {
		this(lookup, master, !lookup.lookupClass().isInterface(), false);
	}

	private ReloadableClass(MethodHandles.Lookup lookup, ClassShape master, boolean keepsSideFieldsInTheObject,
			boolean constructorsStayAsLoaded) throws ReflectiveOperationException {
		this.type = lookup.lookupClass();
		this.lookup = lookup;
		this.master = master;
		this.sideFields = keepsSideFieldsInTheObject
				? lookup.findVarHandle(this.type, MasterRewriter.SIDE_FIELDS, ConcurrentHashMap.class) : null;
		this.constructorsStayAsLoaded = constructorsStayAsLoaded;
	}

	static ReloadableClass loadedBeforeTheAgent(MethodHandles.Lookup lookup, ClassShape master,
			boolean constructorsStayAsLoaded) throws ReflectiveOperationException {
		return new ReloadableClass(lookup, master, false, constructorsStayAsLoaded);
	}

	boolean constructorsStayAsLoaded() {
		return this.constructorsStayAsLoaded;
	}

	Optional<String> reasonItsConstructorsCannotChangeTo(ClassShape newest) {
		if (this.constructorsStayAsLoaded && !newest.constructorCode().equals(this.master.constructorCode())) {
			return Optional.of("it is a record that was loaded before the agent attached, and its constructors changed");
		}
		return Optional.empty();
	}

	Class<?> type() {
		return this.type;
	}

	MethodHandles.Lookup lookup() {
		return this.lookup;
	}

	ClassShape master() {
		return this.master;
	}

	ClassVersion current() {
		return this.current;
	}

	void publish(ClassVersion version) {
		this.current = version;
	}

	boolean constructsAsLoaded(String constructorDescriptor) {
		var loaded = this.master.constructorDelegations().get(constructorDescriptor);
		var newest = this.current.shape().constructorDelegations().get(constructorDescriptor);
		if (loaded == null || newest == null || !loaded.fingerprint().equals(newest.fingerprint())) {
			return false;
		}
		if (loaded.target().equals(this.master.internalName())) {
			return constructsAsLoaded(loaded.targetDescriptor());
		}
		return Registry.find(this.type.getSuperclass())
			.map(superclass -> superclass.constructsAsLoaded(loaded.targetDescriptor()))
			.orElse(true);
	}

	ClassVersion define(byte[] classFile) throws IllegalAccessException {
		var number = this.nextVersionNumber.getAndIncrement();
		var node = ClassFiles.read(classFile);
		var shape = ClassShape.of(node);
		var written = VersionWriter.write(node, number);
		if (written.handleHost().isPresent()) {
			this.lookup.defineClass(written.handleHost().get());
		}
		var versionClass = this.lookup.defineHiddenClassWithClassData(written.classFile(), this, true,
				MethodHandles.Lookup.ClassOption.NESTMATE);
		var version = new ClassVersion(number, classFile, shape, versionClass, written.methods(),
				written.fieldInitializers());
		this.definedVersions.put(number, version);
		return version;
	}

	ClassVersion definedVersion(int number) {
		var version = this.definedVersions.get(number);
		if (version == null) {
			throw new IllegalStateException(this.type.getName() + " has no version " + number);
		}
		return version;
	}

	ConcurrentHashMap<MemberKey, Object> staticSideFields() {
		return this.staticSideFields;
	}

	@SuppressWarnings("unchecked")
	ConcurrentHashMap<MemberKey, Object> sideFieldsOf(Object instance) {
		if (this.sideFields == null) {
			return this.detachedSideFields.of(instance);
		}
		return (ConcurrentHashMap<MemberKey, Object>) this.sideFields.getVolatile(instance);
	}

	@SuppressWarnings("unchecked")
	ConcurrentHashMap<MemberKey, Object> sideFieldsCreatedFor(Object instance) {
		if (this.sideFields == null) {
			return this.detachedSideFields.createdFor(instance);
		}
		var existing = sideFieldsOf(instance);
		if (existing != null) {
			return existing;
		}
		var created = new ConcurrentHashMap<MemberKey, Object>();
		var winner = (ConcurrentHashMap<MemberKey, Object>) this.sideFields.compareAndExchange(instance,
				(ConcurrentHashMap<MemberKey, Object>) null, created);
		return winner == null ? created : winner;
	}

}
