/**
 *
 */
package cs.csss.editor.line;

import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;

/**
 * Class for linear lines.
 */
public class LinearLine extends Line {

	/**
	 * Creates a new linear line whose endpoints are not set.
	 */
	public LinearLine() {}

	/**
	 * Creates a new linear line whose initial endpoints are given by the the given parameters.
	 *
	 * @param source artboard this line belongs to
	 * @param endpoint1X endpoint 1 x coordinate for this line
	 * @param endpoint1Y endpoint 1 y coordinate for this line
	 * @param endpoint2X endpoint 2 x coordinate for this line
	 * @param endpoint2Y endpoint 2 y coordinate for this line
	 */
	public LinearLine(Artboard source , int endpoint1X , int endpoint1Y , int endpoint2X , int endpoint2Y) {

		Objects.requireNonNull(source);

		setEndpoint1(source, endpoint1X, endpoint1Y);
		setEndpoint2(source, endpoint2X, endpoint2Y);

	}

	@RenderThreadOnly @Override protected void plotLine() {

		LineRaster.line(this , endpoint1X , endpoint1Y , endpoint2X , endpoint2Y);

	}

	@Override public String toString() {

		return String.format("Linear line from (%d , %d) to (%d , %d)", endpoint1X , endpoint1Y , endpoint2X , endpoint2Y);

	}

	@SuppressWarnings("unchecked") @Override public LinearLine copy() {

		LinearLine copy = new LinearLine();
		copyInto(copy);
		return copy;

	}

}
