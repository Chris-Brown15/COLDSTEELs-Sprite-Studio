package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.editor.Editor;
import cs.csss.editor.shape.Shape;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Event that detaches a shape from its layer: the shape is removed, but the pixels it drew stay as ordinary paint. Undoing it puts the shape
 * back in charge of its pixels.
 */
public class DetachShapeEvent extends CSSSEvent {

	private final Layer owningLayer;
	private final Shape shape;
	private final Editor editor;
	private final boolean wasActive;

	/**
	 * Creates a detach shape event.
	 *
	 * @param artboard the artboard owning {@code shape}
	 * @param shape a shape of {@code artboard}
	 * @param editor the editor, or {@code null} if no shape needs to stop being active
	 */
	public DetachShapeEvent(Artboard artboard , Shape shape , Editor editor) {

		super(true , false);
		this.shape = Objects.requireNonNull(shape);
		Layer owner = Objects.requireNonNull(artboard).layerOwningShape(shape);
		owningLayer = owner != null ? owner : artboard.activeLayer();
		this.editor = editor;
		wasActive = editor != null && editor.activeShape() == shape;

	}

	@Override public void _do() {

		owningLayer.removeShape(shape);
		shape.detached(true);
		if(wasActive) editor.activeShape(null);

	}

	@Override public void undo() {

		shape.detached(false);
		owningLayer.addShape(shape);
		if(wasActive) editor.activeShape(shape);

	}

}
