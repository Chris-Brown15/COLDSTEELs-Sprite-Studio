package cs.csss.editor;

/**
 * What the break apart brush sends its clicks to: the open break apart menu, which adds and removes the selectors of the group that is
 * brushing. The brush calls these on the render thread while the main thread waits, once per frame while it is the current brush.
 */
public interface BreakApartBrushTarget {

	/**
	 * Called when the interact control is struck over the canvas. Adds the cell under the point to the brushing group, or removes it if the
	 * group has it, and remembers which of the two the rest of the stroke does.
	 *
	 * @param worldX x world coordinate of the cursor
	 * @param worldY y world coordinate of the cursor
	 */
	void press(float worldX , float worldY);

	/**
	 * Called while the interact control stays pressed over the canvas after a press. Does what the press did to the cell under the point, if
	 * it is a different cell.
	 *
	 * @param worldX x world coordinate of the cursor
	 * @param worldY y world coordinate of the cursor
	 */
	void drag(float worldX , float worldY);

	/**
	 * Called every frame with the cursor, so the cell under it can be outlined.
	 *
	 * @param worldX x world coordinate of the cursor
	 * @param worldY y world coordinate of the cursor
	 * @param overCanvas whether the cursor is over the canvas rather than a UI element
	 */
	void hover(float worldX , float worldY , boolean overCanvas);

}
