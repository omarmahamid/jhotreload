package jhotreload;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentHashMap;

final class DetachedSideFields {

	private final ConcurrentHashMap<ObjectIdentity, ConcurrentHashMap<MemberKey, Object>> valuesByObject = new ConcurrentHashMap<>();

	private final ReferenceQueue<Object> collected = new ReferenceQueue<>();

	private static final class ObjectIdentity extends WeakReference<Object> {

		private final int identityHash;

		ObjectIdentity(Object object, ReferenceQueue<Object> collected) {
			super(object, collected);
			this.identityHash = System.identityHashCode(object);
		}

		@Override
		public int hashCode() {
			return this.identityHash;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			var object = get();
			return object != null && other instanceof ObjectIdentity identity && identity.get() == object;
		}

	}

	ConcurrentHashMap<MemberKey, Object> of(Object object) {
		forgetCollectedObjects();
		return this.valuesByObject.get(new ObjectIdentity(object, null));
	}

	ConcurrentHashMap<MemberKey, Object> createdFor(Object object) {
		forgetCollectedObjects();
		return this.valuesByObject.computeIfAbsent(new ObjectIdentity(object, this.collected),
				identity -> new ConcurrentHashMap<>());
	}

	private void forgetCollectedObjects() {
		for (var identity = this.collected.poll(); identity != null; identity = this.collected.poll()) {
			this.valuesByObject.remove(identity);
		}
	}

}
