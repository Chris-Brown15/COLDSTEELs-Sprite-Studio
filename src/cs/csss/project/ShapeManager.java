package cs.csss.project;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import cs.csss.editor.shape.Ellipse;
import cs.csss.editor.shape.Rectangle;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.ColorPixel;
import sc.core.SCShutDown;

/**
 * Holds the shapes of a layer, in the order they were added. Shapes draw into their layer's pixels, so they have nothing to free.
 */
public class ShapeManager implements SCShutDown {

	private final List<Shape> shapes = new ArrayList<>();

	private boolean shutDown = false;

	ShapeManager() {}

	/**
	 * Creates an ellipse in the middle of {@code source} and adds it.
	 */
 	synchronized Ellipse newEllipse(
 	 	Artboard source ,
 	 	int width ,
 	 	int height ,
 	 	ColorPixel borderColor ,
 	 	ColorPixel fillColor ,
 	 	int channelsPerPixel ,
 	 	boolean fill,
 	 	boolean formatColors
 	 ) {

 		assert source != null : "No current artboard";

		Ellipse ellipse = new Ellipse(
			(source.width() - width) / 2 ,
			(source.height() - height) / 2 ,
			width ,
			height ,
			borderColor ,
			fillColor ,
			channelsPerPixel ,
			fill ,
			formatColors
		);

		shapes.add(ellipse);
		return ellipse;

	}

	/**
	 * Creates a rectangle in the middle of {@code source} and adds it.
	 */
 	synchronized Rectangle newRectangle(
 		Artboard source ,
 		int width ,
 		int height ,
 		ColorPixel borderColor ,
 		ColorPixel fillColor ,
 		int channelsPerPixel ,
 		boolean fill,
 		boolean formatColors
 	) {

 		assert source != null : "No current artboard.";

 		Rectangle rectangle = new Rectangle(
 			(source.width() - width) / 2 ,
 			(source.height() - height) / 2 ,
 			width ,
 			height ,
 			borderColor ,
 			fillColor ,
 			channelsPerPixel ,
 			fill,
 			formatColors
 		);

 		shapes.add(rectangle);
 		return rectangle;

 	}

 	synchronized void add(Shape add) {

 		assert add != null;
 		shapes.add(add);

 	}

 	synchronized boolean remove(Shape delete) {

 		assert delete != null;
 		return shapes.remove(delete);

 	}

 	synchronized boolean contains(Shape shape) {

 		assert shape != null;
 		return shapes.contains(shape);

 	}

 	Stream<Ellipse> ellipses() {

 		return shapes.stream().filter(x -> x instanceof Ellipse).map(x -> (Ellipse)x);

 	}

 	Stream<Rectangle> rectangles() {

 		return shapes.stream().filter(x -> x instanceof Rectangle).map(x -> (Rectangle)x);

 	}

 	Stream<Shape> shapes() {

 		return shapes.stream();

 	}

 	/**
 	 * Returns the number of shapes.
 	 */
 	int size() {

 		return shapes.size();

 	}

 	/**
 	 * Returns the shape at {@code index}, in the order shapes were added.
 	 */
 	Shape get(int index) {

 		return shapes.get(index);

 	}

	@Override public synchronized void shutDown() {

		shutDown = true;

	}

	@Override public synchronized boolean isFreed() {

		return shutDown;

	}

}
