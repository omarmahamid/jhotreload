package demo;

public class Square implements Shape {

	private final double side;

	public Square(double side) {
		this.side = side;
	}

	@Override
	public double area() {
		return this.side * this.side;
	}

	@Override
	public String describe() {
		return "square " + this.side;
	}

}
