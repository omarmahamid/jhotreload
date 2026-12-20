package demo;

public record Point(int x, int y) {

	String show() {
		return this.x + "," + this.y + "!";
	}

	int sum() {
		return this.x + this.y;
	}

}
