package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;

/**
 * Renames a subregion and sets its rectangle. The colors of the palette don't move. Undoing restores its old name and rectangle.
 */
@RenderThreadOnly public class EditSubregionEvent extends CSSSEvent {

	private final PaletteSet set;
	private final Subregion subregion;
	private final String oldName , newName;
	private final int oldLeftX , oldBottomY , oldWidth , oldHeight , newLeftX , newBottomY , newWidth , newHeight;

	/**
	 * Creates an edit subregion event.
	 *
	 * @param set the palette set {@code subregion} belongs to
	 * @param subregion a subregion
	 * @param name its new name
	 * @param leftX its new left x index
	 * @param bottomY its new bottom y index
	 * @param width its new width
	 * @param height its new height
	 */
	public EditSubregionEvent(PaletteSet set , Subregion subregion , String name , int leftX , int bottomY , int width , int height) {

		super(true , false);
		this.set = set;
		this.subregion = subregion;
		oldName = subregion.name();
		oldLeftX = subregion.leftX();
		oldBottomY = subregion.bottomY();
		oldWidth = subregion.width();
		oldHeight = subregion.height();
		newName = name;
		newLeftX = leftX;
		newBottomY = bottomY;
		newWidth = width;
		newHeight = height;

	}

	@Override public void _do() {

		set.editSubregion(subregion , newName , newLeftX , newBottomY , newWidth , newHeight);

	}

	@Override public void undo() {

		set.editSubregion(subregion , oldName , oldLeftX , oldBottomY , oldWidth , oldHeight);

	}

}
