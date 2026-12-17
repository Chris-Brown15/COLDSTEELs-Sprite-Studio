package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.editor.Editor;
import cs.csss.editor.line.Line;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Event for removing a line from an artboard and its associated layer.
 */
public class DeleteLineEvent extends CSSSEvent {

	private final Artboard owner;	
	private final Line line;
	private final Layer layer;
	private final Editor editor;
	
	/**
	 * Creates a new delete line event from the given parameters.
	 *  
	 * @param owner artboard owning {@code line}
	 * @param line a line to remove
	 * @param editor the editor
	 * @throws NullPointerException if any parameter is <code>null</code>.
	 */
	public DeleteLineEvent(Artboard owner , Line line , Editor editor) {

		super(true , false);
		this.editor = Objects.requireNonNull(editor);
		this.owner = Objects.requireNonNull(owner);
		this.line = Objects.requireNonNull(line);
		Layer owningLayer = owner.layerOwningLine(line);
		layer = owningLayer != null ? owningLayer : owner.activeLayer();
				
	}

	@Override public void _do() {
		
		line.withdraw(owner , layer);
		layer.removeLine(line);
		editor.activeLine(null);
		
	}

	@Override public void undo() {

		layer.addLine(line);
		line.reapply(owner , layer);
		editor.activeLine(line);
	}

}
