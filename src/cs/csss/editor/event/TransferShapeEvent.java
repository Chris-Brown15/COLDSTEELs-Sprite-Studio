/**
 * 
 */
package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.editor.shape.Shape;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Event representing transferring a shape from the shape brush to the active layer of the current artboard. The shape was added to the
 * layer and drawn while it was dragged out, so doing this the first time changes nothing; undoing takes the shape out of its layer.
 */
public class TransferShapeEvent extends CSSSEvent {

	private final Artboard artboard;
	private final Layer destination;
	private final Shape shape;
	private boolean in = true;
	
	/**
	 * Creates a new transfer shape event.
	 * @param transferTo the artboard to transfer into
	 * @param shape the shape to transfer
	 */
	public TransferShapeEvent(Artboard transferTo , Shape shape) {
		
		super(true , false);
		artboard = Objects.requireNonNull(transferTo);
		destination = transferTo.activeLayer();
		this.shape = Objects.requireNonNull(shape);
		
	}

	@Override public void _do() {

		if(!in) {
			
			destination.addShape(shape);
			shape.reapply(artboard , destination);
			
		}
		
		in = true;
		
	}

	@Override public void undo() {

		if(in) {
			
			shape.withdraw(artboard , destination);
			destination.removeShape(shape);
			
		}
		
		in = false;
		
	}

}
