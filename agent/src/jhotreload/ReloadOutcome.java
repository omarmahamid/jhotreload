package jhotreload;

record ReloadOutcome(String className, Status status, String detail) {

	enum Status {

		RELOADED, UNCHANGED, USED_ON_FIRST_USE, NOT_LOADED_YET, REFUSED, HELD_BACK

	}

	@Override
	public String toString() {
		return this.status + " " + this.className + (this.detail.isEmpty() ? "" : " " + this.detail);
	}

}
