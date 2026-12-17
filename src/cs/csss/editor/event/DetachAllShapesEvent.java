package cs.csss.editor.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import cs.csss.editor.Editor;
import cs.csss.project.CSSSProject;

/**
 * Event that detaches every shape of a project, leaving the pixels they drew as ordinary paint. See {@link DetachShapeEvent}.
 */
public class DetachAllShapesEvent extends CSSSEvent {

	private final List<DetachShapeEvent> detaches = new ArrayList<>();

	/**
	 * Creates a detach all shapes event.
	 *
	 * @param project the project whose shapes are detached
	 * @param editor the editor
	 */
	public DetachAllShapesEvent(CSSSProject project , Editor editor) {

		super(true , false);
		Objects.requireNonNull(project);
		project.forEachNonShallowCopiedArtboard(artboard -> artboard.forAllLayers(layer -> layer.shapesIterator().forEachRemaining(
			shape -> detaches.add(new DetachShapeEvent(artboard , shape , editor))
		)));

	}

	@Override public void _do() {

		for(DetachShapeEvent x : detaches) x._do();

	}

	@Override public void undo() {

		for(int i = detaches.size() - 1 ; i >= 0 ; i--) detaches.get(i).undo();

	}

}
