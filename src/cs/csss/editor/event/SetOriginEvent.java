package cs.csss.editor.event;

import cs.csss.project.nvq.FrameData;

/**
 * Moves an artboard's origin, which its shallow copies share. Undoing moves it back.
 */
public class SetOriginEvent extends CSSSEvent {

	private final FrameData frame;
	private final long oldX , oldY , newX , newY;

	/**
	 * Creates a set origin event.
	 *
	 * @param frame the frame data of an artboard
	 * @param x the new x coordinate in texels from the artboard's left edge, as an NVQ raw
	 * @param y the new y coordinate in texels from the artboard's bottom edge, as an NVQ raw
	 */
	public SetOriginEvent(FrameData frame , long x , long y) {

		super(false , false);
		this.frame = frame;
		oldX = frame.originX();
		oldY = frame.originY();
		newX = x;
		newY = y;

	}

	@Override public void _do() {

		frame.origin(newX , newY);

	}

	@Override public void undo() {

		frame.origin(oldX , oldY);

	}

}
