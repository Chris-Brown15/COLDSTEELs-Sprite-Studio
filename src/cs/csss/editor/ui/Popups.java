package cs.csss.editor.ui;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkStyleWindow;
import org.lwjgl.nuklear.NkStyleWindowHeader;

import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Helpers for the windows the LHS opens beside its elements: the brush options and the color customizer.
 *
 * <p>
 * 	A popup is shown by adding it to Nuklear's list of user interfaces and hidden by removing it, see {@link #sync}. A popup isn't movable
 * 	or scalable, since Nuklear only takes a window's bounds every frame when it is neither, which lets popups be placed each frame.
 * </p>
 */
final class Popups {

	/**
	 * Pixels between a popup and the element it opens beside.
	 */
	static final int GAP = 4;

	private Popups() {}

	/**
	 * Places {@code ui} to the right of an element whose right edge is {@code sourceRightX}, with its top level with {@code sourceTopY},
	 * moved up as needed so its bottom stays inside the window, but not above the file panel.
	 *
	 * @param ui a popup
	 * @param sourceRightX right edge of the element it opens beside
	 * @param sourceTopY top of the element it opens beside
	 * @param width width of the popup
	 * @param height height of the popup
	 * @param windowHeight height of the window
	 */
	static void placeRightOf(SCUserInterface ui , int sourceRightX , int sourceTopY , int width , int height , int windowHeight) {

		int top = sourceTopY;
		if(top + height > windowHeight) top = Math.max(FilePanel.HEIGHT , windowHeight - height);
		ui.positioner.leftX(sourceRightX + GAP).topY(top).width(width).height(height);

	}

	/**
	 * Adds {@code ui} to Nuklear's user interfaces if {@code wanted} and it isn't there, or removes it if not {@code wanted} and it is.
	 * Call every frame from the layout of the element that owns the popup. That element was added before the popup, and STEEL lays the
	 * user interfaces out by index, so adding or removing a later one doesn't skip any.
	 *
	 * @param nuklear the Nuklear factory
	 * @param ui a popup
	 * @param wanted whether it should be showing
	 */
	static void sync(SCNuklear nuklear , SCUserInterface ui , boolean wanted) {

		boolean present = nuklear.hasUserInterface(ui);
		if(wanted && !present) {

			//in case it was hidden by its close button and Nuklear hasn't freed it yet
			ui.show();
			nuklear.addUserInterface(ui);

		} else if(!wanted && present) nuklear.removeUserInterface(ui);

	}

	/**
	 * Returns the height of a window's title bar in the current style.
	 *
	 * @param context the Nuklear context
	 * @return Height of a title bar in pixels.
	 */
	static float headerHeight(NkContext context) {

		NkStyleWindow window = context.style().window();
		NkStyleWindowHeader header = window.header();
		return context.style().font().height() + 2 * header.padding().y() + 2 * header.label_padding().y();

	}

	/**
	 * Returns the height a window needs to show rows of {@code rowHeights}, given the current style, including its title bar if
	 * {@code titled}.
	 *
	 * @param context the Nuklear context
	 * @param titled whether the window has a title bar
	 * @param rowHeights heights of the rows the window lays out
	 * @param rowCount number of rows in {@code rowHeights} to use
	 * @return Height in pixels.
	 */
	static int windowHeight(NkContext context , boolean titled , float[] rowHeights , int rowCount) {

		NkStyleWindow window = context.style().window();
		float height = 2 * window.padding().y() + 2 * window.border() + 4;
		if(titled) height += headerHeight(context);
		for(int i = 0 ; i < rowCount ; i++) height += rowHeights[i] + (i > 0 ? window.spacing().y() : 0);
		return (int) Math.ceil(height);

	}

}
