package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardTransform;
import cs.csss.project.CSSSProject;

/**
 * Reflects or rotates a whole artboard. See {@link Artboard#transform(ArtboardTransform)}.
 */
@RenderThreadOnly public class TransformArtboardEvent extends CSSSEvent {

	private final Artboard artboard;
	private final ArtboardTransform transform;

	/**
	 * Creates a transform artboard event.
	 *
	 * @param project the project
	 * @param artboard artboard to transform; if it is a shallow copy, its source is transformed, which transforms the copy as well
	 * @param transform the transform to apply
	 * @throws NullPointerException if any parameter is {@code null}.
	 * @throws IllegalArgumentException if {@code transform} swaps axes and the artboard is not square.
	 */
	public TransformArtboardEvent(CSSSProject project , Artboard artboard , ArtboardTransform transform) {

		super(true , false);

		Objects.requireNonNull(artboard);
		this.artboard = project.isCopy(artboard) ? project.getSource(artboard) : artboard;
		this.transform = Objects.requireNonNull(transform);

		if(transform.swapsAxes() && this.artboard.width() != this.artboard.height()) {

			throw new IllegalArgumentException(this.artboard.name + " is not square, so it cannot be rotated a quarter turn.");

		}

	}

	@Override public void _do() {

		artboard.transform(transform);

	}

	@Override public void undo() {

		artboard.transform(transform.inverse());

	}

}
