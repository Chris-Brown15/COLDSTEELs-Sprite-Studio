package cs.csss.editor.event;

import cs.csss.project.nvq.FrameData;
import cs.csss.project.nvq.FrameData.Tag;

/**
 * Adds a tag to an artboard's frame data, which its shallow copies share. Undoing removes it again.
 */
public class AddTagEvent extends CSSSEvent {

	private final FrameData frame;
	private final Tag tag;
	private final int index;

	/**
	 * Creates an add tag event, adding after the frame's existing tags.
	 *
	 * @param frame the frame data of an artboard
	 * @param tag the tag to add, whose type accepts its payload
	 */
	public AddTagEvent(FrameData frame , Tag tag) {

		super(false , false);
		this.frame = frame;
		this.tag = tag;
		index = frame.tags().size();

	}

	@Override public void _do() {

		frame.addTag(index , tag);

	}

	@Override public void undo() {

		frame.removeTag(index);

	}

}
