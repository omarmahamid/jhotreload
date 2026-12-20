package demo;

public interface Shape {

	double area();

	default String unit() {
		return "cm";
	}

}
