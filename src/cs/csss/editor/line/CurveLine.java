package cs.csss.editor.line;

import cs.csss.annotation.RenderThreadOnly;

/**
 * A smooth curve that passes through endpoint 1, each control point in order, then endpoint 2: a centripetal Catmull-Rom spline. Each point
 * only bends the curve near it, and centripetal spacing keeps the curve from looping or overshooting between points that are close.
 *
 * <p>
 * 	Each span between two neighboring points is turned into the cubic Bezier curve with the same shape and drawn as one, using the points
 * 	on either side of the span. The ends are given a mirrored neighbor so the curve leaves its endpoints toward the next point.
 * </p>
 */
public class CurveLine extends PointLine {

	//one span as a cubic Bezier curve
	private final float[] spanX = new float[4] , spanY = new float[4];

	/**
	 * Creates a new curve.
	 */
	public CurveLine() {}

	@RenderThreadOnly @Override protected void plotLine() {

		int count = fillPoints();
		if(count == 2) {

			LineRaster.line(this , endpoint1X , endpoint1Y , endpoint2X , endpoint2Y);
			return;

		}

		for(int i = 0 ; i < count - 1 ; i++) {

			//the span from point i to point i + 1, with the points around it, mirroring the ends
			float x0 , y0 , x3 , y3;
			if(i == 0) {

				x0 = 2 * pointsX[0] - pointsX[1];
				y0 = 2 * pointsY[0] - pointsY[1];

			} else {

				x0 = pointsX[i - 1];
				y0 = pointsY[i - 1];

			}

			if(i == count - 2) {

				x3 = 2 * pointsX[i + 1] - pointsX[i];
				y3 = 2 * pointsY[i + 1] - pointsY[i];

			} else {

				x3 = pointsX[i + 2];
				y3 = pointsY[i + 2];

			}

			spanToBezier(x0 , y0 , pointsX[i] , pointsY[i] , pointsX[i + 1] , pointsY[i + 1] , x3 , y3);
			LineRaster.bezier(this , spanX , spanY , 0 , 4);

		}

	}

	/*
	 * Writes the cubic Bezier control points of the centripetal Catmull-Rom span from (x1 , y1) to (x2 , y2) into spanX and spanY. The
	 * distances between neighbors are raised to the power of one half, which is what makes the spline centripetal.
	 */
	private void spanToBezier(float x0 , float y0 , float x1 , float y1 , float x2 , float y2 , float x3 , float y3) {

		float d1 = (float) Math.sqrt(Math.hypot(x1 - x0 , y1 - y0));
		float d2 = (float) Math.sqrt(Math.hypot(x2 - x1 , y2 - y1));
		float d3 = (float) Math.sqrt(Math.hypot(x3 - x2 , y3 - y2));

		spanX[0] = x1;
		spanY[0] = y1;
		spanX[3] = x2;
		spanY[3] = y2;

		//coincident neighbors give no direction, so the handle stays on its point
		if(d1 < 1e-4f || d2 < 1e-4f) {

			spanX[1] = x1;
			spanY[1] = y1;

		} else {

			float denominator = 3 * d1 * (d1 + d2);
			float a = d1 * d1 , b = d2 * d2 , c = 2 * a + 3 * d1 * d2 + b;
			spanX[1] = (a * x2 - b * x0 + c * x1) / denominator;
			spanY[1] = (a * y2 - b * y0 + c * y1) / denominator;

		}

		if(d3 < 1e-4f || d2 < 1e-4f) {

			spanX[2] = x2;
			spanY[2] = y2;

		} else {

			float denominator = 3 * d3 * (d3 + d2);
			float a = d3 * d3 , b = d2 * d2 , c = 2 * a + 3 * d3 * d2 + b;
			spanX[2] = (a * x1 - b * x3 + c * x2) / denominator;
			spanY[2] = (a * y1 - b * y3 + c * y2) / denominator;

		}

	}

	@Override public String toString() {

		return String.format("Curve from (%d , %d) to (%d , %d)", endpoint1X , endpoint1Y , endpoint2X , endpoint2Y);

	}

	@SuppressWarnings("unchecked") @Override public CurveLine copy() {

		CurveLine copy = new CurveLine();
		copyInto(copy);
		return copy;

	}

}
