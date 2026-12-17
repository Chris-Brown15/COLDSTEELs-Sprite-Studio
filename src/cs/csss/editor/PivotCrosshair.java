package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Draws the point a selection is rotated about: a circle with a cross through it.
 */
public final class PivotCrosshair {

	private PivotCrosshair() {}

	/**
	 * How far from the pivot, in screen pixels, a click still grabs it.
	 */
	public static final float GRAB_RADIUS = 8f;

	private static final int
		LIGHT_COLOR = 0xffffffff ,
		DARK_COLOR = 0xff000000;

	private static final float THICKNESS = 2f;

	/**
	 * Draws the crosshair, always the same size on screen.
	 *
	 * @param frame the NanoVG frame
	 * @param worldX world x of the pivot
	 * @param worldY world y of the pivot
	 * @param worldUnitsPerScreenPixel size of a screen pixel in world units
	 */
	@RenderThreadOnly public static void render(SCNanoVGFrame frame , float worldX , float worldY , float worldUnitsPerScreenPixel) {

		float radius = GRAB_RADIUS * worldUnitsPerScreenPixel;
		float reach = radius * 1.6f;

		//dark under light so it can be seen on any art
		for(int pass = 0 ; pass < 2 ; pass++) {

			frame.newPath().circle(worldX , worldY , radius)
				.strokeColor(pass == 0 ? DARK_COLOR : LIGHT_COLOR)
				.strokeWidth(pass == 0 ? THICKNESS * 2 : THICKNESS)
				.stroke()
				.closePath();

			frame.newPath().strokeColor(pass == 0 ? DARK_COLOR : LIGHT_COLOR).strokeWidth(pass == 0 ? THICKNESS * 2 : THICKNESS)
				.moveTo(worldX - reach , worldY).lineTo(worldX + reach , worldY)
				.moveTo(worldX , worldY - reach).lineTo(worldX , worldY + reach)
				.stroke()
				.closePath();

		}

	}

}
