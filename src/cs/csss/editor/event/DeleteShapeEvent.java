/**
 * 
 */
package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.editor.Editor;
import cs.csss.editor.shape.Shape;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Event to remove a shape from an artboard, taking its pixels out of its layer. The shape should be in the artboard when the event is
 * created.
 */
public class DeleteShapeEvent extends CSSSEvent {

	private final Artboard artboard;
	private final Layer owningLayer;
	private final Shape shape;
	private final Editor editor;
	private final boolean wasActive;
	
	/**
	 * Event to remove a shape from the given artboard.
	 * 
	 * @param artboard the artboard to remove from
	 * @param shape the shape to remove from {@code artboard}
	 * @param editor the editor
	 */
	public DeleteShapeEvent(Artboard artboard , Shape shape , Editor editor) {

		super(true , false);
		this.artboard = Objects.requireNonNull(artboard);
		this.shape = Objects.requireNonNull(shape);
		this.editor = Objects.requireNonNull(editor);
		Layer owner = artboard.layerOwningShape(shape);
		owningLayer = owner != null ? owner : artboard.activeLayer();
		wasActive = editor.activeShape() == shape;

	}

	@Override public void _do() {

		shape.withdraw(artboard , owningLayer);
		owningLayer.removeShape(shape);
		if(wasActive) editor.activeShape(null);

	}

	@Override public void undo() {

		owningLayer.addShape(shape);
		shape.reapply(artboard , owningLayer);
		if(wasActive) editor.activeShape(shape);

	}

}
