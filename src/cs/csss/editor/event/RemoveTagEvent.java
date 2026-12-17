package cs.csss.editor.event;

import cs.csss.project.nvq.FrameData;
import cs.csss.project.nvq.FrameData.Tag;

/**
 * Removes a tag from an artboard's frame data, which its shallow copies share. Undoing puts it back where it was.
 */
public class RemoveTagEvent extends CSSSEvent {

	private final FrameData frame;
	private final int index;
	private final Tag tag;

	/**
	 * Creates a remove tag event.
	 *
	 * @param frame the frame data of an artboard
	 * @param index position of the tag to remove
	 */
	public RemoveTagEvent(FrameData frame , int index) {

		super(false , false);
		this.frame = frame;
		this.index = index;
		tag = frame.tags().get(index);

	}

	@Override public void _do() {

		frame.removeTag(index);

	}

	@Override public void undo() {

		frame.addTag(index , tag);

	}

}
