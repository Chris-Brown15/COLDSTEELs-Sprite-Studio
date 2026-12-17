package cs.csss.editor;

/**
 * How far one notch of the scroll wheel turns the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush}'s selection while Ctrl
 * is held.
 */
public enum RotationStep {

	/**
	 * A quarter turn.
	 */
	QUARTER(90 , "Rotate 90 degrees per notch") ,

	/**
	 * An eighth of a turn.
	 */
	EIGHTH(45 , "Rotate 45 degrees per notch") ,

	/**
	 * Fifteen degrees.
	 */
	FIFTEEN(15 , "Rotate 15 degrees per notch") ,

	/**
	 * Five degrees.
	 */
	FIVE(5 , "Rotate 5 degrees per notch");

	private final int degrees;
	private final String label;

	private RotationStep(int degrees , String label) {

		this.degrees = degrees;
		this.label = label;

	}

	/**
	 * Returns the angle of a step.
	 *
	 * @return Degrees turned by a notch.
	 */
	public int degrees() {

		return degrees;

	}

	/**
	 * Returns the name shown for this step.
	 *
	 * @return Name of this step.
	 */
	public String label() {

		return label;

	}

}
