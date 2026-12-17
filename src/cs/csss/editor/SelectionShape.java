package cs.csss.editor;

/**
 * The shape the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush} makes selections in.
 */
public enum SelectionShape {

	/**
	 * A box dragged out between two pixels.
	 */
	RECTANGLE("Rectangle") ,

	/**
	 * A loop of points on pixel corners, which selects the pixels inside it.
	 */
	LASSO("Lasso");

	private final String label;

	private SelectionShape(String label) {

		this.label = label;

	}

	/**
	 * Returns the name shown for this shape.
	 *
	 * @return Name of this shape.
	 */
	public String label() {

		return label;

	}

}
