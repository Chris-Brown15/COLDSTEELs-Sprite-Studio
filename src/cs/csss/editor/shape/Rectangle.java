package cs.csss.editor.shape;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * Class for creating rectangular shapes. The border is the outermost ring of the rectangle's box.
 */
public class Rectangle extends Shape {

	/**
	 * Creates a new rectangle from the given parameters with the specified border color and fill color.
	 *
	 * @param leftX left x index of this rectangle
	 * @param bottomY bottom y index of this rectangle
	 * @param width width of this rectangle
	 * @param height height of this rectangle
	 * @param borderColor color of the border of this rectangle
	 * @param fillColor color of the inside of this rectangle
	 * @param channelsPerPixel channels per pixel of colors for this rectangle
	 * @param fill whether to initially fill this rectangle
	 * @param formatColors whether to reformat {@code borderColor} and {@code fillColor} according to the semantics of
	 * 					   {@link Shape#formatColor(ColorPixel, ChannelBuffer, int)}
	 */
	public Rectangle(
		int leftX ,
		int bottomY ,
		int width ,
		int height ,
		ColorPixel borderColor ,
		ColorPixel fillColor ,
		int channelsPerPixel ,
		boolean fill,
		boolean formatColors
	) {

		super(leftX , bottomY , width , height , borderColor , fillColor , channelsPerPixel , fill , formatColors);

	}

	@RenderThreadOnly @Override protected void plotShape() {

		int rightX = leftX + width - 1 , topY = bottomY + height - 1;

		for(int x = leftX ; x <= rightX ; x++) {

			border(x , bottomY);
			border(x , topY);

		}

		for(int y = bottomY + 1 ; y < topY ; y++) {

			border(leftX , y);
			border(rightX , y);

		}

		for(int y = bottomY + 1 ; y < topY ; y++) for(int x = leftX + 1 ; x < rightX ; x++) inside(x , y);

	}

	@SuppressWarnings("unchecked") @Override public Rectangle copy() {

		Rectangle copy = new Rectangle(leftX , bottomY , width , height , borderColor , fillColor , channelsPerPixel , fill , false);
		copyInto(copy);
		return copy;

	}

	@Override public String toString() {

		return String.format("Rectangle %d x %d at (%d, %d)" , width , height , leftX , bottomY);

	}

}
