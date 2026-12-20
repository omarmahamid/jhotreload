package demo;

public interface Shape {

	double area();

	String describe();

	default String unit() {
		return "mm";
	}

	default String label() {
		return "shape:" + describe();
	}

}
