package cs.csss.editor.ui;

import org.lwjgl.nuklear.NkContext;

import cs.csss.annotation.RenderThreadOnly;
import sc.core.graphics.nanovg.SCNanoVG;
import sc.core.ui.SCElements.SCUI;
import sc.core.ui.SCNuklear;
import sc.core.ui.SCUIPositioner;
import sc.core.ui.ext.unidirection_resize.SCEUnidirectionalResizeWidget;

/**
 * The space the animation panel, the Tile Set Editor and Level Tiles share: between the brush strip and the right side panel, down to the
 * right side panel's bottom. Only one of them shows at a time.
 *
 * <p>
 * 	The top edge follows the color panel until the user drags it with the panel's {@link SCEUnidirectionalResizeWidget}. Then it stays where
 * 	it was dropped, for every panel in the slot, including after a panel is hidden and shown again, until the program closes. Dropping it
 * 	within {@link #SNAP_DISTANCE} pixels of the default makes it follow the color panel again.
 * </p>
 *
 * <p>
 * 	While the right side panel's inspector is minimized, the bottom of that column is empty, so the right edge can be dragged too, out to
 * 	the column's right side but never left of its default, beside the column. The slot is that wide only while the inspector stays
 * 	minimized; the dropped right edge is remembered for the next time it is, until the program closes, and dropping it within
 * 	{@link #SNAP_DISTANCE} pixels of the default forgets it.
 * </p>
 */
public class PanelSlot {

	/**
	 * Smallest width and height a panel in the slot is given, whether the panels around it leave little room or the user drags its top
	 * down.
	 */
	public static final int MIN_SIZE = 200;

	/**
	 * Smallest height the user can drag a panel in the slot to. The animation panel's preview column needs about this much to show its
	 * transport, scrub bar and filmstrip without clipping them.
	 */
	public static final int MIN_DRAGGED_HEIGHT = 300;

	/**
	 * How close in pixels to the default top a dropped edge must be to go back to following the color panel.
	 */
	public static final int SNAP_DISTANCE = 8;

	//at most one widget per panel in the slot
	private static final int MAX_PANELS = 3;

	private final LHSPanel lhs;
	private final RHSPanel rhs;
	private final SCNuklear nuklear;
	private final SCNanoVG nano;

	//the top the user dropped the edge at, or -1 to follow the color panel
	private int customTop = -1;

	//the right edge the user dropped while the inspector was minimized, or -1 to stay beside the right side panel
	private int customRight = -1;

	private final SCUI[] panels = new SCUI[MAX_PANELS];
	private final SCEUnidirectionalResizeWidget[] resizers = new SCEUnidirectionalResizeWidget[MAX_PANELS];
	private int numberPanels = 0;

	//the widget updated last frame, and whether it was dragging then
	private SCEUnidirectionalResizeWidget lastResizer;
	private boolean wasDragging = false;

	/**
	 * Creates the slot.
	 *
	 * @param lhs the left side panel, whose brush strip and color panel the slot sits beside and below
	 * @param rhs the right side panel, which the slot sits beside
	 * @param nuklear the Nuklear factory, whose interact control drags the edge
	 * @param nano the NanoVG the resize triangle is drawn with
	 */
	public PanelSlot(LHSPanel lhs , RHSPanel rhs , SCNuklear nuklear , SCNanoVG nano) {

		this.lhs = lhs;
		this.rhs = rhs;
		this.nuklear = nuklear;
		this.nano = nano;

	}

	/**
	 * Places {@code ui} in the slot: its positioner reads this slot's edges every frame, and its top edge can be dragged, as can its right
	 * edge while the inspector is minimized. The UI should be neither movable nor scalable.
	 *
	 * @param ui a panel's user interface
	 * @throws IllegalStateException if the slot already holds as many panels as it can.
	 */
	public void attach(SCUI ui) {

		if(numberPanels == MAX_PANELS) throw new IllegalStateException("The panel slot is full.");

		followSlot(ui.positioner);

		//update turns the right edge on while the inspector is minimized
		SCEUnidirectionalResizeWidget resizer = new SCEUnidirectionalResizeWidget(ui , nano , nuklear.interactControl() , true , true);
		resizer.setEdges(false , false , true , false);
		resizer.setMinimumSize(0 , MIN_DRAGGED_HEIGHT);

		panels[numberPanels] = ui;
		resizers[numberPanels] = resizer;
		numberPanels++;

	}

	/**
	 * Updates the resizer of {@code showing}, which drags the top edge, and the right edge while the inspector is minimized, and draws the
	 * triangle while the cursor is near one. Call it after Nuklear has rendered, so the triangle is drawn over the UI.
	 *
	 * @param context the Nuklear context
	 * @param showing the user interface of the panel showing in the slot, or {@code null} if none is or its edge mustn't take the press
	 */
	@RenderThreadOnly public void update(NkContext context , SCUI showing) {

		SCEUnidirectionalResizeWidget resizer = resizerOf(showing);

		//the panel changed in the middle of a drag; the old one keeps the top it was given
		if(resizer != lastResizer && wasDragging) finishDrag(panelOf(lastResizer));

		lastResizer = resizer;

		if(resizer == null) {

			wasDragging = false;
			return;

		}

		//a drag already under way on the right edge goes on if the inspector is expanded meanwhile
		resizer.setEdges(false , rhs.inspectorMinimized() , true , false);
		resizer.setMinimumSize(Math.max(0 , defaultRight() - leftX()) , MIN_DRAGGED_HEIGHT);
		resizer.update(context);

		boolean dragging = resizer.dragging();
		//keeps a right edge being dragged inside the column; during a top drag the width setter overrides this anyway
		if(dragging) {

			SCUIPositioner positioner = showing.positioner;
			int maxWidth = rhs.rightX() - positioner.leftX();
			if(positioner.width() > maxWidth) positioner.width(maxWidth);

		}

		if(wasDragging && !dragging) finishDrag(showing);
		wasDragging = dragging;

	}

	/**
	 * Returns whether the cursor is at an edge of the slot that can be dragged or is dragging one, so a press there is meant for the resizer and not for the canvas
	 * under it.
	 *
	 * @return Whether the resizer is hovered or dragging.
	 */
	public boolean engaged() {

		return lastResizer != null && (lastResizer.hovering() || lastResizer.dragging());

	}

	/**
	 * Returns whether an edge of the slot is being dragged.
	 *
	 * @return Whether the showing panel's resizer is dragging.
	 */
	public boolean dragging() {

		return lastResizer != null && lastResizer.dragging();

	}

	/**
	 * Returns the left edge of the slot.
	 *
	 * @return Left x coordinate of the slot.
	 */
	public int leftX() {

		return lhs.stripRightX() + Popups.GAP;

	}

	/**
	 * Returns the top edge of the slot: just below the color panel, or where the user dropped it, kept so the slot is at least
	 * {@link #MIN_DRAGGED_HEIGHT} high.
	 *
	 * @return Top y coordinate of the slot.
	 */
	public int topY() {

		if(customTop < 0) return lhs.belowColorPanelY();
		return clampTop(customTop);

	}

	/**
	 * Returns the width of the slot: up to the right side panel, or to where the user dropped the right edge while the inspector is
	 * minimized.
	 *
	 * @return Width of the slot.
	 */
	public int width() {

		int right = customRight >= 0 && rhs.inspectorMinimized() ? clampRight(customRight) : defaultRight();
		return Math.max(MIN_SIZE , right - leftX());

	}

	/**
	 * Returns the height of the slot, from its top to the bottom of the right side panel.
	 *
	 * @return Height of the slot.
	 */
	public int height() {

		return Math.max(MIN_SIZE , rhs.bottomY() - topY());

	}

	private void finishDrag(SCUI panel) {

		if(panel == null) return;

		SCUIPositioner positioner = panel.positioner;
		int dropped = positioner.topY();
		customTop = Math.abs(dropped - lhs.belowColorPanelY()) <= SNAP_DISTANCE ? -1 : clampTop(dropped);

		//a top drag leaves the width at the slot's, which drops the right edge where it already is
		if(rhs.inspectorMinimized()) {

			int right = positioner.leftX() + positioner.width();
			customRight = Math.abs(right - defaultRight()) <= SNAP_DISTANCE ? -1 : clampRight(right);

		}

		//the widget clears the dragged axis's setters when a drag begins, so the drag's values hold until they are put back
		followSlot(positioner);

	}

	private void followSlot(SCUIPositioner positioner) {

		positioner.leftXSetter(this::leftX).widthSetter(this::width).topYSetter(this::topY).heightSetter(this::height);

	}

	//the right edge beside the right side panel
	private int defaultRight() {

		return rhs.leftX() - Popups.GAP;

	}

	private int clampRight(int right) {

		return Math.max(defaultRight() , Math.min(right , rhs.rightX()));

	}

	private int clampTop(int top) {

		return Math.max(0 , Math.min(top , rhs.bottomY() - MIN_DRAGGED_HEIGHT));

	}

	private SCEUnidirectionalResizeWidget resizerOf(SCUI ui) {

		if(ui == null) return null;
		for(int i = 0 ; i < numberPanels ; i++) if(panels[i] == ui) return resizers[i];
		return null;

	}

	private SCUI panelOf(SCEUnidirectionalResizeWidget resizer) {

		if(resizer == null) return null;
		for(int i = 0 ; i < numberPanels ; i++) if(resizers[i] == resizer) return panels[i];
		return null;

	}

}
