/**
 *
 */
package cs.csss.editor.line;

import cs.csss.annotation.RenderThreadOnly;

/**
 * A Bezier curve from endpoint 1 to endpoint 2, using every control point. Its degree is one more than the number of control points, so
 * each point pulls on the whole curve and the curve passes through none of them.
 */
public class BezierLine extends PointLine {

	/**
	 * Creates a new bezier line.
	 */
	public BezierLine() {}

	@RenderThreadOnly @Override protected void plotLine() {

		//filled first, since filling can replace the arrays
		int count = fillPoints();
		LineRaster.bezier(this , pointsX , pointsY , 0 , count);

	}

	@Override public String toString() {

		return String.format("Bezier line from (%d , %d) to (%d , %d)", endpoint1X , endpoint1Y , endpoint2X , endpoint2Y);

	}

	@SuppressWarnings("unchecked") @Override public BezierLine copy() {

		BezierLine copy = new BezierLine();
		copyInto(copy);
		return copy;

	}

}
