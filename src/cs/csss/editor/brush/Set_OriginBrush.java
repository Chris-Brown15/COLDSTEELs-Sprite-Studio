package cs.csss.editor.brush;

import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.SetOriginEvent;
import cs.csss.project.Artboard;
import cs.csss.project.nvq.FrameData;

/**
 * Places the clicked artboard's origin, the point NVQ placements position it by, at the nearest half texel under the cursor: a texel's
 * corner, the middle of an edge, or its center. Chosen from the Origin section of the artboard inspector rather than the brush strip.
 */
public class Set_OriginBrush extends CSSSBrush {

	/**
	 * Creates the brush.
	 */
	public Set_OriginBrush() {

		super("Set Origin places an artboard's origin where it is clicked, snapped to the nearest half texel." , false);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return new SetOriginEvent(artboard.frameData() , snapped(artboard , editor , 0) , snapped(artboard , editor , 1));

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		if(!super.canUse(artboard , editor , xIndex , yIndex) || !editor.cursorInBoundsForBrush()) return false;
		//only when the origin would move, otherwise holding the mouse would push an undoable event every frame
		FrameData frame = artboard.frameData();
		return snapped(artboard , editor , 0) != frame.originX() || snapped(artboard , editor , 1) != frame.originY();

	}

	/**
	 * Returns the cursor's position along an axis in texels from the artboard's left or bottom edge, snapped to the nearest half texel, as
	 * an NVQ raw.
	 */
	private static long snapped(Artboard artboard , Editor editor , int axis) {

		float[] cursor = editor.cursorCoords();
		float local = axis == 0 ? cursor[0] - artboard.leftX() : cursor[1] - artboard.bottomY();
		float limit = axis == 0 ? artboard.width() : artboard.height();
		double halves = Math.round(Math.clamp(local , 0f , limit) * 2.0);
		//half texels are exact in raws, which have 24 fractional bits
		return (long) (halves * (1L << 23));

	}

}
