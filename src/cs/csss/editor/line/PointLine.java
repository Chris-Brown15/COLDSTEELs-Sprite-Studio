package cs.csss.editor.line;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

import org.joml.Vector2f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;

/**
 * A line shaped by control points between its endpoints, such as a {@link BezierLine} or a {@link CurveLine}.
 */
public abstract class PointLine extends Line {

	/**
	 * Control points between the endpoints, in order, in artboard coordinates.
	 */
	protected final List<Vector2f> controlPoints = new ArrayList<>();

	/**
	 * Endpoint 1, the control points, then endpoint 2, filled by {@link #fillPoints()} and reused between draws.
	 */
	protected float[] pointsX = new float[8] , pointsY = new float[8];

	/**
	 * Adds a control point at the end of the control points, unless one is already at that position. Coordinates outside {@code source}
	 * are moved to its nearest edge.
	 *
	 * @param source the artboard owning this line
	 * @param x x coordinate of the point
	 * @param y y coordinate of the point
	 */
	public void controlPoint(Artboard source , int x , int y) {

		Objects.requireNonNull(source);
		int xFinal = clampX(source , x) , yFinal = clampY(source , y);
		for(Vector2f point : controlPoints) if(point.x == xFinal && point.y == yFinal) return;
		controlPoints.add(new Vector2f(xFinal , yFinal));

	}

	/**
	 * Returns the control point at {@code index}.
	 *
	 * @param index index of a control point
	 * @return The control point.
	 */
	public Vector2f controlPoint(int index) {

		Objects.checkIndex(index , controlPoints.size());
		return controlPoints.get(index);

	}

	/**
	 * Removes and returns the control point at {@code index}.
	 *
	 * @param index index of a control point
	 * @return The removed point.
	 */
	public Vector2f removePoint(int index) {

		Objects.checkIndex(index , controlPoints.size());
		return controlPoints.remove(index);

	}

	/**
	 * Inserts {@code point} at {@code index}, moving it inside {@code artboard} if needed.
	 *
	 * @param artboard the artboard owning this line
	 * @param index index to insert at, up to the number of control points
	 * @param point the point
	 */
	public void addPoint(Artboard artboard , int index , Vector2f point) {

		Objects.checkIndex(index , controlPoints.size() + 1);
		Objects.requireNonNull(artboard);
		clampInto(artboard , Objects.requireNonNull(point));
		controlPoints.add(index , point);

	}

	/**
	 * Adds {@code point} at the end of the control points, moving it inside {@code artboard} if needed.
	 *
	 * @param artboard the artboard owning this line
	 * @param point the point
	 */
	public void addPoint(Artboard artboard , Vector2f point) {

		Objects.requireNonNull(artboard);
		clampInto(artboard , Objects.requireNonNull(point));
		controlPoints.add(point);

	}

	/**
	 * Moves the control point at {@code originalIndex} to {@code newIndex}, shifting the points between.
	 *
	 * @param originalIndex current index of a control point
	 * @param newIndex index it moves to
	 */
	public void movePoint(int originalIndex , int newIndex) {

		int size = controlPoints.size();
		Objects.checkIndex(originalIndex , size);
		Objects.checkIndex(newIndex , size);
		controlPoints.add(newIndex , controlPoints.remove(originalIndex));

	}

	/**
	 * Returns the number of control points.
	 *
	 * @return Number of control points.
	 */
	public int numberControlPoints() {

		return controlPoints.size();

	}

	/**
	 * Returns an iterator over the control points.
	 *
	 * @return Iterator over the control points.
	 */
	public Iterator<Vector2f> controlPoints() {

		return controlPoints.iterator();

	}

	/**
	 * Writes endpoint 1, the control points and endpoint 2 into {@link #pointsX} and {@link #pointsY}, growing them if needed.
	 *
	 * @return Number of points written.
	 */
	protected int fillPoints() {

		int count = controlPoints.size() + 2;
		if(pointsX.length < count) {

			pointsX = new float[count * 2];
			pointsY = new float[count * 2];

		}

		pointsX[0] = endpoint1X;
		pointsY[0] = endpoint1Y;
		for(int i = 0 ; i < controlPoints.size() ; i++) {

			Vector2f point = controlPoints.get(i);
			pointsX[i + 1] = point.x;
			pointsY[i + 1] = point.y;

		}

		pointsX[count - 1] = endpoint2X;
		pointsY[count - 1] = endpoint2Y;
		return count;

	}

	@RenderThreadOnly @Override public void translate(Artboard artboard , int x , int y) {

		for(Vector2f point : controlPoints) point.set(clampX(artboard , (int) point.x + x) , clampY(artboard , (int) point.y + y));
		super.translate(artboard , x , y);

	}

	/**
	 * Copies this line's endpoints, color, thickness and control points into {@code copy}.
	 *
	 * @param copy a new line
	 */
	protected void copyInto(PointLine copy) {

		super.copyInto(copy);
		for(Vector2f point : controlPoints) copy.controlPoints.add(new Vector2f(point));

	}

	private static void clampInto(Artboard artboard , Vector2f point) {

		point.x = clampX(artboard , (int) point.x);
		point.y = clampY(artboard , (int) point.y);

	}

	private static int clampX(Artboard source , int x) {

		return Math.max(0 , Math.min(x , source.width() - 1));

	}

	private static int clampY(Artboard source , int y) {

		return Math.max(0 , Math.min(y , source.height() - 1));

	}

}
