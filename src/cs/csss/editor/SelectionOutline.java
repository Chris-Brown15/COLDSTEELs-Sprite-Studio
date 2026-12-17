package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Draws the dashed black and white outline of a {@link PixelSelection}, which shows up over any color. The thickness and dash length are
 * fixed in screen pixels, so they look the same at every zoom.
 */
final class SelectionOutline {

	private static final int
		LIGHT_COLOR = 0xffffffff ,
		DARK_COLOR = 0xff000000;

	//on screen size of the outline, in screen pixels
	private static final float
		THICKNESS = 2f ,
		DASH_LENGTH = 6f ,
		MARKER_SIZE = 8f;

	/**
	 * Draws the outline of a rectangle.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 * @param leftX left edge in world coordinates
	 * @param bottomY bottom edge in world coordinates
	 * @param rightX right edge in world coordinates
	 * @param topY top edge in world coordinates
	 * @param worldUnitsPerScreenPixel how many world units one screen pixel covers at the current zoom
	 */
	@RenderThreadOnly static void rectangle(SCNanoVGFrame frame , float leftX , float bottomY , float rightX , float topY , float worldUnitsPerScreenPixel) {

		//stroke widths are given to NanoVG in screen pixels as is, so only the dash length, which is measured along world space positions,
		//needs converting
		frame.newPath()
			.strokeColor(LIGHT_COLOR)
			.strokeWidth(THICKNESS)
			.moveTo(leftX , bottomY)
			.lineTo(rightX , bottomY)
			.lineTo(rightX , topY)
			.lineTo(leftX , topY)
			.lineTo(leftX , bottomY)
			.stroke()
			.closePath();

		float dash = DASH_LENGTH * worldUnitsPerScreenPixel;

		frame.newPath().strokeColor(DARK_COLOR).strokeWidth(THICKNESS);
		dashes(frame , leftX , bottomY , rightX , bottomY , dash);
		dashes(frame , rightX , bottomY , rightX , topY , dash);
		dashes(frame , rightX , topY , leftX , topY , dash);
		dashes(frame , leftX , topY , leftX , bottomY , dash);
		frame.stroke().closePath();

	}

	/**
	 * Draws the boundary of a selection that is not a box as the same white line and black dashes as {@link #rectangle}.
	 *
	 * @param offsetX world x of the run coordinates' origin
	 * @param offsetY world y of the run coordinates' origin
	 * @param runs axis aligned runs as {@code {startX , startY , endX , endY}} groups
	 * @param length number of ints of {@code runs} in use
	 */
	@RenderThreadOnly static void segments(SCNanoVGFrame frame , float offsetX , float offsetY , int[] runs , int length , float worldUnitsPerScreenPixel) {

		frame.newPath().strokeColor(LIGHT_COLOR).strokeWidth(THICKNESS);
		for(int i = 0 ; i < length ; i += 4) {

			frame.moveTo(offsetX + runs[i] , offsetY + runs[i + 1]);
			frame.lineTo(offsetX + runs[i + 2] , offsetY + runs[i + 3]);

		}

		frame.stroke().closePath();

		float dash = DASH_LENGTH * worldUnitsPerScreenPixel;

		frame.newPath().strokeColor(DARK_COLOR).strokeWidth(THICKNESS);
		for(int i = 0 ; i < length ; i += 4) {

			dashes(frame , offsetX + runs[i] , offsetY + runs[i + 1] , offsetX + runs[i + 2] , offsetY + runs[i + 3] , dash);

		}

		frame.stroke().closePath();

	}

	/**
	 * Draws a lasso that is being made: a line through its points, a fainter line from the last point to the corner the cursor is over,
	 * and a box on the first point, which is where the loop would be closed, and on the last. The line is solid since it can have any
	 * slope.
	 *
	 * @param originX world x of the artboard's corner {@code (0 , 0)}
	 * @param originY world y of the artboard's corner {@code (0 , 0)}
	 * @param cornerX x of each point, in artboard corners
	 * @param cornerY y of each point, in artboard corners
	 * @param count number of points
	 * @param hoverX x of the corner under the cursor, negative for none
	 * @param hoverY y of the corner under the cursor, negative for none
	 */
	@RenderThreadOnly static void path(
		SCNanoVGFrame frame ,
		float originX ,
		float originY ,
		int[] cornerX ,
		int[] cornerY ,
		int count ,
		int hoverX ,
		int hoverY ,
		float worldUnitsPerScreenPixel
	) {

		if(count == 0) return;

		//dark under light so the line can be seen on any art
		for(int pass = 0 ; pass < 2 ; pass++) {

			frame.newPath().strokeColor(pass == 0 ? DARK_COLOR : LIGHT_COLOR).strokeWidth(pass == 0 ? THICKNESS * 2 : THICKNESS);
			frame.moveTo(originX + cornerX[0] , originY + cornerY[0]);
			for(int i = 1 ; i < count ; i++) frame.lineTo(originX + cornerX[i] , originY + cornerY[i]);
			frame.stroke().closePath();

		}

		int last = count - 1;
		if(hoverX >= 0 && hoverY >= 0 && (hoverX != cornerX[last] || hoverY != cornerY[last])) {

			frame.newPath().strokeColor(LIGHT_COLOR & 0x80ffffff).strokeWidth(THICKNESS)
				.moveTo(originX + cornerX[last] , originY + cornerY[last])
				.lineTo(originX + hoverX , originY + hoverY)
				.stroke()
				.closePath();

		}

		float half = MARKER_SIZE * worldUnitsPerScreenPixel / 2f;
		marker(frame , originX + cornerX[0] , originY + cornerY[0] , half);
		if(last > 0) marker(frame , originX + cornerX[last] , originY + cornerY[last] , half);

	}

	private static void marker(SCNanoVGFrame frame , float centerX , float centerY , float half) {

		frame.newPath().strokeColor(DARK_COLOR).strokeWidth(THICKNESS * 2)
			.moveTo(centerX - half , centerY - half)
			.lineTo(centerX + half , centerY - half)
			.lineTo(centerX + half , centerY + half)
			.lineTo(centerX - half , centerY + half)
			.lineTo(centerX - half , centerY - half)
			.stroke()
			.closePath();

		frame.newPath().strokeColor(LIGHT_COLOR).strokeWidth(THICKNESS)
			.moveTo(centerX - half , centerY - half)
			.lineTo(centerX + half , centerY - half)
			.lineTo(centerX + half , centerY + half)
			.lineTo(centerX - half , centerY + half)
			.lineTo(centerX - half , centerY - half)
			.stroke()
			.closePath();

	}

	/**
	 * Adds every other dash of an axis aligned edge to the current path.
	 */
	static void dashes(SCNanoVGFrame frame , float startX , float startY , float endX , float endY , float dash) {

		float length = Math.abs(endX - startX) + Math.abs(endY - startY);
		float directionX = Math.signum(endX - startX);
		float directionY = Math.signum(endY - startY);

		for(float traveled = 0 ; traveled < length ; traveled += dash * 2) {

			float dashEnd = Math.min(traveled + dash , length);
			frame.moveTo(startX + directionX * traveled , startY + directionY * traveled);
			frame.lineTo(startX + directionX * dashEnd , startY + directionY * dashEnd);

		}

	}

	private SelectionOutline() {}

}
