package cs.csss.editor.line;

import cs.csss.annotation.RenderThreadOnly;

/**
 * Turns lines and curves into pixels for {@link Line}s, without leaving gaps and without allocating. Lines use Bresenham's algorithm.
 * Curves are sampled often enough that neighboring samples are at most a pixel apart, and the samples are joined by lines.
 *
 * <p>
 * 	A curve is never longer than its control polygon, the path through its control points in order, so sampling it once per pixel of that
 * 	path's length puts consecutive samples no more than a pixel apart, whatever the curve's shape. The scratch arrays are shared, so this
 * 	is only used on the render thread.
 * </p>
 */
final class LineRaster {

	//control point coordinates for de Casteljau's algorithm, grown as needed
	private static float[] scratchX = new float[16] , scratchY = new float[16];

	private LineRaster() {}

	/**
	 * Plots every pixel of the line from {@code (x0 , y0)} to {@code (x1 , y1)}, both ends included.
	 *
	 * @param line the line to plot into
	 * @param x0 x index of the start
	 * @param y0 y index of the start
	 * @param x1 x index of the end
	 * @param y1 y index of the end
	 */
	@RenderThreadOnly static void line(Line line , int x0 , int y0 , int x1 , int y1) {

		int dx = Math.abs(x1 - x0) , sx = x0 < x1 ? 1 : -1;
		int dy = -Math.abs(y1 - y0) , sy = y0 < y1 ? 1 : -1;
		int error = dx + dy;

		while(true) {

			line.plot(x0 , y0);
			if(x0 == x1 && y0 == y1) return;
			int doubled = 2 * error;
			if(doubled >= dy) {

				error += dy;
				x0 += sx;

			}

			if(doubled <= dx) {

				error += dx;
				y0 += sy;

			}

		}

	}

	/**
	 * Plots the Bezier curve whose control points are {@code (xs[i] , ys[i])} for {@code i} from {@code from} to {@code from + count - 1}.
	 * The curve starts at the first point and ends at the last.
	 *
	 * @param line the line to plot into
	 * @param xs x coordinates of control points
	 * @param ys y coordinates of control points
	 * @param from index of the first control point
	 * @param count number of control points, at least 1
	 */
	@RenderThreadOnly static void bezier(Line line , float[] xs , float[] ys , int from , int count) {

		if(count == 1) {

			line.plot(Math.round(xs[from]) , Math.round(ys[from]));
			return;

		}

		float length = 0;
		for(int i = from + 1 ; i < from + count ; i++) length += (float) Math.hypot(xs[i] - xs[i - 1] , ys[i] - ys[i - 1]);
		int steps = Math.max(1 , (int) Math.ceil(length));

		int previousX = Math.round(xs[from]) , previousY = Math.round(ys[from]);
		line.plot(previousX , previousY);

		if(scratchX.length < count) {

			scratchX = new float[count * 2];
			scratchY = new float[count * 2];

		}

		for(int step = 1 ; step <= steps ; step++) {

			float t = step / (float) steps;
			System.arraycopy(xs , from , scratchX , 0 , count);
			System.arraycopy(ys , from , scratchY , 0 , count);
			//de Casteljau: repeatedly interpolate between neighbors until one point is left
			for(int level = count - 1 ; level > 0 ; level--) for(int i = 0 ; i < level ; i++) {

				scratchX[i] += (scratchX[i + 1] - scratchX[i]) * t;
				scratchY[i] += (scratchY[i + 1] - scratchY[i]) * t;

			}

			int x = Math.round(scratchX[0]) , y = Math.round(scratchY[0]);
			if(x == previousX && y == previousY) continue;
			line(line , previousX , previousY , x , y);
			previousX = x;
			previousY = y;

		}

	}

}
