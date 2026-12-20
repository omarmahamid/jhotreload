package jhotreload;

record MemberKey(String name, String descriptor) {

	@Override
	public String toString() {
		return this.name + this.descriptor;
	}

}
