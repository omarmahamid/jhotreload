package demo;

public class GoldBadge extends Badge {

	private boolean shiny;

	public GoldBadge(String text) {
		super(text + " through the v3 super call");
	}

	public GoldBadge(String text, int stars, boolean shiny) {
		super(shiny ? text.toUpperCase() : text, stars);
		this.shiny = shiny;
	}

	@Override
	public String show() {
		return super.show() + " shiny=" + this.shiny + " v3";
	}

}
