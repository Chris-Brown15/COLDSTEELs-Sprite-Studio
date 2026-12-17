package cs.csss.editor.shape;

import java.util.Arrays;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;

/**
 * Class for creating elliptical shapes. The ellipse is the largest that fits its box, which can be any width and height.
 *
 * <p>
 * 	The border is drawn with Alois Zingl's integer ellipse algorithm ("A Rasterizing Algorithm for Drawing Curves", 2012), which steps
 * 	around the ellipse one pixel at a time, so it never has gaps and needs no number of steps. The inside is filled across each row
 * 	between the border's leftmost and rightmost pixels.
 * </p>
 */
public class Ellipse extends Shape {

	//leftmost and rightmost border pixel of each row of the box, shared since drawing happens on the render thread only
	private static int[] rowLeft = new int[64] , rowRight = new int[64];

	/**
	 * Creates a new ellipse.
	 *
	 * @param leftX left x index of the ellipse's box
	 * @param bottomY bottom y index of the ellipse's box
	 * @param width width of the box
	 * @param height height of the box
	 * @param borderColor color of the border
	 * @param fillColor color of the inside
	 * @param channelsPerPixel channels per pixel of the layer the ellipse is in
	 * @param fill whether the inside is filled
	 * @param formatColors whether to reformat the colors for this shape's channels
	 */
	public Ellipse(
		int leftX ,
		int bottomY ,
		int width ,
		int height ,
		ColorPixel borderColor ,
		ColorPixel fillColor ,
		int channelsPerPixel ,
		boolean fill ,
		boolean formatColors
	) {

		super(leftX , bottomY , width , height , borderColor , fillColor , channelsPerPixel , fill , formatColors);

	}

	@RenderThreadOnly @Override protected void plotShape() {

		if(rowLeft.length < height) {

			rowLeft = new int[height * 2];
			rowRight = new int[height * 2];

		}

		Arrays.fill(rowLeft , 0 , height , Integer.MAX_VALUE);
		Arrays.fill(rowRight , 0 , height , Integer.MIN_VALUE);

		long a = width - 1 , b = height - 1 , b1 = b & 1;
		double dx = 4 * (1.0 - a) * b * b , dy = 4 * (b1 + 1) * a * a;
		double error = dx + dy + b1 * a * a;
		double a8 = 8.0 * a * a , b8 = 8.0 * b * b;

		int x0 = leftX , x1 = leftX + width - 1;
		int y0 = bottomY + (int) ((b + 1) / 2) , y1 = y0 - (int) b1;

		do {

			edge(x1 , y0);
			edge(x0 , y0);
			edge(x0 , y1);
			edge(x1 , y1);
			double doubled = 2 * error;
			if(doubled <= dy) {

				y0++;
				y1--;
				error += dy += a8;

			}

			if(doubled >= dx || 2 * error > dy) {

				x0++;
				x1--;
				error += dx += b8;

			}

		} while(x0 <= x1);

		//flat ellipses stop early, so their tips are finished here
		while(y0 - y1 <= b) {

			edge(x0 - 1 , y0);
			edge(x1 + 1 , y0++);
			edge(x0 - 1 , y1);
			edge(x1 + 1 , y1--);

		}

		for(int row = 0 ; row < height ; row++) {

			int y = bottomY + row;
			for(int x = rowLeft[row] + 1 ; x < rowRight[row] ; x++) inside(x , y);

		}

	}

	//draws a border pixel and widens its row's span
	private void edge(int x , int y) {

		int row = y - bottomY;
		if(row < 0 || row >= height) return;

		border(x , y);
		if(x < rowLeft[row]) rowLeft[row] = x;
		if(x > rowRight[row]) rowRight[row] = x;

	}

	/**
	 * Returns half the width of this ellipse's box, rounded down.
	 *
	 * @return Horizontal radius.
	 */
	public int xRadius() {

		return width / 2;

	}

	/**
	 * Returns half the height of this ellipse's box, rounded down.
	 *
	 * @return Vertical radius.
	 */
	public int yRadius() {

		return height / 2;

	}

	@SuppressWarnings("unchecked") @Override public Ellipse copy() {

		Ellipse copy = new Ellipse(leftX , bottomY , width , height , borderColor , fillColor , channelsPerPixel , fill , false);
		copyInto(copy);
		return copy;

	}

	@Override public String toString() {

		return String.format("Ellipse %d x %d at (%d, %d)" , width , height , leftX , bottomY);

	}

}
