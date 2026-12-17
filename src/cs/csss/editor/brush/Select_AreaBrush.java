package cs.csss.editor.brush;

import java.util.concurrent.atomic.AtomicInteger;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.editor.PivotCrosshair;
import cs.csss.editor.LassoSelection;
import cs.csss.editor.PixelSelection;
import cs.csss.editor.RegionClipboard;
import cs.csss.editor.RegionClipboard.Source;
import cs.csss.editor.RegionLayerMode;
import cs.csss.editor.RegionMasks;
import cs.csss.editor.RegionPreview;
import cs.csss.editor.RegionSignature;
import cs.csss.editor.RotSpriteMapBuilder;
import cs.csss.editor.RotationStep;
import cs.csss.editor.SelectionAreaRenders;
import cs.csss.editor.SelectionBox;
import cs.csss.editor.SelectionShape;
import cs.csss.editor.TransformMap;
import cs.csss.editor.TransformRequest;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.DeleteRegionEvent;
import cs.csss.editor.event.ImportToPaletteEvent;
import cs.csss.editor.event.PasteRegionEvent;
import cs.csss.editor.event.TransformRegionEvent;
import cs.csss.engine.Control;
import cs.csss.engine.ControlChord;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;
import cs.csss.project.PaletteArtboard;
import cs.csss.ui.menus.Dialogue;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Brush for selecting an area, by a rectangle or a lasso, and cutting, copying, pasting, deleting, moving, scaling and rotating it.
 * <ul>
 * 	<li>Left drag selects a rectangle; a click without dragging clears the selection. With the lasso shape, pressing places points on pixel
 * 		corners, releasing pauses, and returning to an earlier point selects the loop between them.</li>
 * 	<li>Ctrl + C copies, Ctrl + X cuts, Delete deletes and Escape clears the selection.</li>
 * 	<li>Ctrl + V starts a paste that follows the cursor; left click places it and Escape cancels it.</li>
 * 	<li>Right drag inside the selection moves its contents.</li>
 * 	<li>Shift + scroll scales the selection by a pixel on its longer side per notch, and Ctrl + scroll rotates it a quarter turn per
 * 		notch. Releasing the keys places the result.</li>
 * </ul>
 * Every placed change is one undoable event. Moved, pasted, scaled and rotated pixels never erase what is beneath the empty positions of
 * the selection.
 */
@RenderThreadOnly public class Select_AreaBrush extends CSSSBrush {

	/**
	 * The preview of lifted, moved, transformed or floating pixels, or {@code null} when nothing is lifted.
	 */
	public static volatile SelectionAreaRenders render;

	/**
	 * Draws the preview of lifted, moved, transformed or floating pixels, if there is one.
	 */
	public static void renderSelectionRegion() {

		if(render != null) render.draw();

	}

	/**
	 * Frees the preview of lifted pixels, if there is one.
	 */
	public static void resetRender() {

		if(render != null) {

			render.shutDown();
			render = null;

		}

	}

	private enum Mode {

		IDLE ,
		//left button held, stretching the selection
		SELECTING ,
		//right button held, the selection's contents are lifted and follow the cursor
		MOVING ,
		//shift or ctrl held after scrolling, the selection's contents are lifted and shown scaled or rotated
		TRANSFORMING ,
		//the clipboard's contents follow the cursor until placed
		FLOATING

	}

	private final SelectionBox box = new SelectionBox();
	private final LassoSelection lasso = new LassoSelection();

	//whichever of box and lasso was last begun
	private PixelSelection selection = box;

	//the shape new selections are made in, chosen in the brush's options menu
	private volatile SelectionShape selectionShape = SelectionShape.RECTANGLE;

	//read on the main thread to decide whether undo takes back a lasso point instead of an event
	private volatile boolean lassoInProgress = false;

	//set from the main thread when the options menu picks the rectangle, handled on the next update
	private volatile boolean discardLassoRequested = false;

	//corner of the artboard under the cursor
	private final int[] corner = new int[2];

	//scroll notches arrive on the main thread and are applied in update
	private final AtomicInteger
		pendingScaleSteps = new AtomicInteger() ,
		pendingAngleDegrees = new AtomicInteger();

	//how far a notch turns the selection, chosen in the brush's options menu; holding Shift as well turns by a degree
	private volatile RotationStep rotationStep = RotationStep.FIFTEEN;

	//read on the main thread to decide whether scrolling belongs to this brush
	private volatile boolean acceptsScroll = false;

	//set from the main thread by floatClipboard, handled on the next update
	private volatile boolean floatRequested = false;

	private Mode mode = Mode.IDLE;

	//which layers the operations act on, chosen in the brush's options menu
	private volatile RegionLayerMode layerMode = RegionLayerMode.ACTIVE_ONLY;

	//the layers lifted from, and what each held in the selection, indexed [layer][row][column]
	private Layer[] liftedLayers;
	private LookupPixel[][][] lifted;

	//the clipboard's contents as shown while floating
	private RegionPreview.Quad[] floatPreview;

	private Artboard liftedFrom;
	private CSSSProject floatingProject;

	private int
		//the region lifted from
		liftLeftX ,
		liftBottomY ,
		liftWidth ,
		liftHeight ,
		//pixel the move started on
		pressX ,
		pressY ,
		//where the moved, transformed or floating contents would be placed
		placeLeftX ,
		placeBottomY ,
		scaleSteps ,
		//clockwise
		angleDegrees;

	private final RotSpriteMapBuilder transformBuilder = new RotSpriteMapBuilder();

	//the point the selection is rotated about, in pixels of its artboard on the half pixel grid, and the selection it belongs to
	private double pivotX , pivotY;
	private Artboard pivotArtboard;
	private int pivotLeftX , pivotBottomY , pivotWidth , pivotHeight;

	//right button held on the pivot, so the cursor moves it
	private boolean draggingPivot;

	//whether the transformed contents are the lifted contents, in which case there is nothing to place
	private boolean transformIdentity;

	private LookupPixel[][][] transformed;

	//which positions of the lifted region are selected, and where they are once transformed; null for a rectangle
	private boolean[][] liftMask , transformedMask;

	private Artboard floatingOver;

	private float worldUnitsPerScreenPixel = 1f;
	private final float[] screenToWorld = new float[2];

	/**
	 * Creates the select area brush.
	 */
	public Select_AreaBrush() {

		super(
			"Left drag to select an area. Ctrl + C copies, Ctrl + X cuts, Ctrl + V pastes and Delete deletes. Right drag inside the selection "
			+ "to move it. Shift + scroll scales it and Ctrl + scroll rotates it. Double click the brush icon to choose whether these act on only the "
			+ "active layer or on all unlocked layers, and whether you select with a rectangle or a lasso. The lasso joins pixel corners: hold the left "
			+ "button to add points, release to pause, press again to carry on, and return to an earlier point to select the loop. Ctrl + Z takes "
			+ "a point back." ,
			true
		);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		throw new UnsupportedOperationException("The select area brush pushes its events from update.");

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return false;

	}

	@Override public void update(Artboard current , Editor editor) {

		CSSSProject project = editor.project();

		float originX = editor.screenToWorld(0 , 0 , screenToWorld)[0];
		worldUnitsPerScreenPixel = Math.abs(editor.screenToWorld(1 , 0 , screenToWorld)[0] - originX);

		//the selected artboard may have been deleted, or a different project loaded
		if(selection.active() && !isLive(selection.artboard() , project)) {

			abandon();
			selection.clear();

		}

		if(lasso.inProgress() && !isLive(lasso.artboard() , project)) lasso.clear();

		if(selection.active()) syncPivot();

		if(discardLassoRequested) {

			discardLassoRequested = false;
			if(lasso.inProgress()) lasso.clear();

		}

		if(mode == Mode.FLOATING && project != floatingProject) abandon();

		//a layer type deleted during a move or transform frees its layers, which can't be placed back
		if(liftedLayers != null) for(Layer layer : liftedLayers) if(layer.isFreed()) {

			abandon();
			break;

		}

		float[] cursor = editor.cursorCoords();
		boolean pointerFree = editor.cursorInBoundsForBrush() && project != null && !project.freemoveMode();
		boolean keysFree = Dialogue.numberOpenDialogues() == 0;

		//the line the next lasso point would make follows the cursor
		if(lasso.inProgress()) {

			cornerUnder(lasso.artboard() , cursor , corner);
			lasso.hover(corner[0] , corner[1]);

		}

		if(floatRequested) {

			floatRequested = false;
			if(project != null && !editor.clipboard().empty()) startFloating(editor , project , cursor);

		}

		switch(mode) {

			case IDLE -> updateIdle(editor , project , cursor , pointerFree , keysFree);
			case SELECTING -> updateSelecting(cursor);
			case MOVING -> updateMoving(editor , cursor , keysFree);
			case TRANSFORMING -> updateTransforming(editor , cursor , pointerFree , keysFree);
			case FLOATING -> updateFloating(editor , project , cursor , pointerFree , keysFree);

		}

		//scroll notches only count while idle or transforming
		if(mode != Mode.IDLE && mode != Mode.TRANSFORMING) clearPendingScrolls();
		acceptsScroll = selection.active() && (mode == Mode.IDLE || mode == Mode.TRANSFORMING);
		lassoInProgress = lasso.inProgress();

	}

	private void updateIdle(Editor editor , CSSSProject project , float[] cursor , boolean pointerFree , boolean keysFree) {

		RegionClipboard clipboard = editor.clipboard();

		if(draggingPivot) {

			if(selection.active() && Control.MOVE_SELECTION_AREA.pressed()) dragPivot(selection.artboard() , cursor);
			else draggingPivot = false;
			return;

		}

		if(keysFree && ControlChord.SELECTION_PASTE.struck() && project != null && !clipboard.empty()) {

			startFloating(editor , project , cursor);
			return;

		}

		//Escape throws away a lasso that isn't closed yet
		if(lasso.inProgress() && keysFree && Control.SELECTION_CANCEL.struck()) lasso.clear();

		if(selection.active()) {

			Artboard artboard = selection.artboard();

			if(keysFree) {

				//the layers are only worked out when a key is struck, and cut copies and deletes over the same ones
				if(ControlChord.SELECTION_COPY.struck()) copySelection(clipboard , effectiveMode(project).layersOf(artboard));
				else if(ControlChord.SELECTION_CUT.struck()) {

					Layer[] layers = effectiveMode(project).layersOf(artboard);
					copySelection(clipboard , layers);
					deleteSelection(editor , layers);

				} else if(Control.SELECTION_DELETE.struck()) deleteSelection(editor , effectiveMode(project).layersOf(artboard));
				else if(Control.SELECTION_CANCEL.struck()) selection.clear();

			}

			int scaleNotches = pendingScaleSteps.getAndSet(0);
			int turnDegrees = pendingAngleDegrees.getAndSet(0);
			if(selection.active() && (scaleNotches != 0 || turnDegrees != 0) && editable(project , artboard)) {

				startTransforming(editor , scaleNotches , turnDegrees);
				return;

			}

			//the circle of the crosshair is grabbed before the selection under it
			if(selection.active() && pointerFree && Control.MOVE_SELECTION_AREA.struck() && onPivot(artboard , cursor)) {

				draggingPivot = true;
				return;

			}

			if(selection.active() && pointerFree && Control.MOVE_SELECTION_AREA.struck() && editable(project , artboard)) {

				int[] pixel = pixelUnder(artboard , cursor);
				if(selection.contains(artboard , pixel[0] , pixel[1])) {

					startMoving(editor , pixel);
					return;

				}

			}

		} else clearPendingScrolls();

		if(pointerFree && Control.ARTBOARD_INTERACT.struck()) {

			Artboard under = artboardUnder(project , cursor);
			if(under == null) return;

			if(selectionShape == SelectionShape.LASSO) {

				cornerUnder(under , cursor , corner);

				//pressing again on the artboard of a lasso that was paused carries on from its last point
				if(lasso.inProgress() && lasso.artboard() == under) lasso.dragTo(corner[0] , corner[1]);
				else {

					box.clear();
					lasso.begin(under , corner[0] , corner[1]);

				}

				selection = lasso;
				if(lasso.inProgress()) mode = Mode.SELECTING;
				return;

			}

			lasso.clear();
			selection = box;

			int[] pixel = pixelUnder(under , cursor);
			selection.begin(under , pixel[0] , pixel[1]);
			mode = Mode.SELECTING;

		}

	}

	private void updateSelecting(float[] cursor) {

		if(selection == lasso) {

			//releasing pauses the lasso, and it is done once the path closes; a click doesn't clear it
			if(Control.ARTBOARD_INTERACT.pressed()) {

				cornerUnder(lasso.artboard() , cursor , corner);
				lasso.dragTo(corner[0] , corner[1]);
				if(!lasso.inProgress()) mode = Mode.IDLE;
				return;

			}

			lasso.end();
			mode = Mode.IDLE;
			return;

		}

		if(Control.ARTBOARD_INTERACT.pressed()) {

			int[] pixel = pixelUnder(selection.artboard() , cursor);
			selection.dragTo(pixel[0] , pixel[1]);
			return;

		}

		//a click without a drag clears the selection
		if(!selection.dragged()) selection.clear();
		mode = Mode.IDLE;

	}

	private void startMoving(Editor editor , int[] pixel) {

		lift(editor.project());
		pressX = pixel[0];
		pressY = pixel[1];
		placeLeftX = liftLeftX;
		placeBottomY = liftBottomY;
		showPreview(editor , RegionPreview.stack(liftedLayers , lifted , liftedFrom.activeLayer()));
		movePreview(liftedFrom , placeLeftX , placeBottomY);
		mode = Mode.MOVING;

	}

	private void updateMoving(Editor editor , float[] cursor , boolean keysFree) {

		if(keysFree && Control.SELECTION_CANCEL.struck()) {

			abandon();
			return;

		}

		int[] pixel = pixelUnder(liftedFrom , cursor);
		placeLeftX = liftLeftX + pixel[0] - pressX;
		placeBottomY = liftBottomY + pixel[1] - pressY;
		movePreview(liftedFrom , placeLeftX , placeBottomY);

		if(Control.MOVE_SELECTION_AREA.pressed()) return;

		if(placeLeftX == liftLeftX && placeBottomY == liftBottomY) abandon();
		else place(editor , lifted , liftMask);

	}

	private void startTransforming(Editor editor , int scaleNotches , int turnDegrees) {

		lift(editor.project());
		scaleSteps = 0;
		angleDegrees = 0;

		//the builder smooths over all the lifted layers at once so they stay lined up
		transformBuilder.prepare(liftWidth , liftHeight , RegionSignature.of(lifted , liftWidth , liftHeight));
		mode = Mode.TRANSFORMING;
		applyTransform(editor , scaleNotches , turnDegrees);

	}

	private void updateTransforming(Editor editor , float[] cursor , boolean pointerFree , boolean keysFree) {

		if(keysFree && Control.SELECTION_CANCEL.struck()) {

			abandon();
			return;

		}

		//the pivot can be moved part way through, which turns the selection about the new point
		boolean pivotMoved = false;
		if(draggingPivot) {

			if(Control.MOVE_SELECTION_AREA.pressed()) pivotMoved = dragPivot(liftedFrom , cursor);
			else draggingPivot = false;

		} else if(pointerFree && Control.MOVE_SELECTION_AREA.struck() && onPivot(liftedFrom , cursor)) draggingPivot = true;

		int scaleNotches = pendingScaleSteps.getAndSet(0);
		int turnDegrees = pendingAngleDegrees.getAndSet(0);
		if(scaleNotches != 0 || turnDegrees != 0 || pivotMoved) applyTransform(editor , scaleNotches , turnDegrees);

		//the transform is placed once both modifier keys and the pivot are released
		if(Control.PRELIM.pressed() || Control.PRELIM2.pressed() || draggingPivot) return;

		if(transformIdentity) abandon();
		else place(editor , transformed , transformedMask);

	}

	/**
	 * Recomputes the transformed contents from the original lifted contents, rotated about the pivot, and shows them.
	 */
	private void applyTransform(Editor editor , int scaleNotches , int turnDegrees) {

		scaleSteps += scaleNotches;
		angleDegrees += turnDegrees;

		//beyond twice the artboard's size, the result would be clipped away anyway
		int maxSide = 2 * Math.max(liftedFrom.width() , liftedFrom.height());
		TransformMap map = transformBuilder.build(
			new TransformRequest(liftWidth , liftHeight , scaleSteps , angleDegrees , maxSide , pivotX - liftLeftX , pivotY - liftBottomY)
		);
		//keep the steps the scroll has actually reached, so scrolling back past a limit responds immediately
		scaleSteps = map.scaleSteps();

		transformed = new LookupPixel[lifted.length][][];
		for(int i = 0 ; i < lifted.length ; i++) transformed[i] = map.apply(lifted[i]);

		//a turned rectangle is no longer a rectangle, so the result is selected by the positions it covers
		boolean[][] covered = map.apply(liftMask != null ? liftMask : allSelected(liftWidth , liftHeight));
		transformedMask = isRectangle(covered) ? null : covered;
		transformIdentity = map.identity();
		placeLeftX = liftLeftX + map.offsetX();
		placeBottomY = liftBottomY + map.offsetY();

		showPreview(editor , RegionPreview.stack(liftedLayers , transformed , liftedFrom.activeLayer()));
		movePreview(liftedFrom , placeLeftX , placeBottomY);

	}

	private void startFloating(Editor editor , CSSSProject project , float[] cursor) {

		abandon();

		RegionClipboard clipboard = editor.clipboard();
		floatPreview = clipboard.previewStack(project);
		floatingProject = project;
		showPreview(editor , floatPreview);
		mode = Mode.FLOATING;
		followCursor(project , cursor);

	}

	private void updateFloating(Editor editor , CSSSProject project , float[] cursor , boolean pointerFree , boolean keysFree) {

		if(keysFree && Control.SELECTION_CANCEL.struck()) {

			abandon();
			return;

		}

		followCursor(project , cursor);

		if(!pointerFree || !Control.ARTBOARD_INTERACT.struck() || floatingOver == null) return;

		//pasting into an uneditable artboard does nothing, the paste keeps following the cursor
		if(!editable(project , floatingOver)) return;

		RegionClipboard clipboard = editor.clipboard();
		PasteRegionEvent paste;

		if(floatingOver instanceof PaletteArtboard asCanvas) {

			//the palette editor takes the clipboard's primary slice into the active layer of its canvas
			if(!clipboard.canPasteInto(floatingOver.activeLayer())) return;

			//art copied from an artboard into the palette can also point the copied pixels at the cells it lands in
			Source source = clipboard.source();
			LookupPixel[][] contents = clipboard.toLookups(clipboard.paletteIn(project));
			paste = source != null ?
				new ImportToPaletteEvent(asCanvas , placeLeftX , placeBottomY , contents , source , editor.remapImports()) :
				new PasteRegionEvent(floatingOver , placeLeftX , placeBottomY , contents);

		} else {

			//each slice goes to the layer it pairs with; if none does, the paste keeps following the cursor
			Layer[] targets = effectiveMode(project).layersOf(floatingOver);
			LookupPixel[][][] grids = clipboard.toLookups(floatingOver , targets , project);
			boolean any = false;
			for(LookupPixel[][] grid : grids) any |= grid != null;
			if(!any) return;

			paste = new PasteRegionEvent(floatingOver , targets , placeLeftX , placeBottomY , grids , clipboard.mask());

		}

		editor.eventPush(paste);
		reselect(floatingOver , paste , placeLeftX , placeBottomY , clipboard.mask());
		endSession();

	}

	/**
	 * Moves the floating paste so it is centered on the cursor, snapped to the pixels of the artboard under the cursor if there is one.
	 */
	private void followCursor(CSSSProject project , float[] cursor) {

		int width = floatPreview[0].grid()[0].length;
		int height = floatPreview[0].grid().length;

		floatingOver = artboardUnder(project , cursor);

		if(floatingOver != null) {

			int[] pixel = pixelUnder(floatingOver , cursor);
			placeLeftX = pixel[0] - width / 2;
			placeBottomY = pixel[1] - height / 2;
			movePreview(floatingOver , placeLeftX , placeBottomY);

		} else {

			float worldLeftX = (float)Math.floor(cursor[0]) - width / 2;
			float worldBottomY = (float)Math.floor(cursor[1]) - height / 2;
			placePreview(worldLeftX , worldBottomY);

		}

	}

	/**
	 * Records the contents of the layers the mode acts on in the selection and hides them from the artboard's image, without changing the
	 * layers, so they appear picked up. Whatever is beneath them shows through.
	 */
	private void lift(CSSSProject project) {

		liftedFrom = selection.artboard();
		liftLeftX = selection.leftX();
		liftBottomY = selection.bottomY();
		liftWidth = selection.width();
		liftHeight = selection.height();

		liftedLayers = effectiveMode(project).layersOf(liftedFrom);
		lifted = new LookupPixel[liftedLayers.length][][];
		for(int i = 0 ; i < lifted.length ; i++) lifted[i] = liftedLayers[i].get(liftLeftX , liftBottomY , liftWidth , liftHeight);

		//only the selected positions are picked up; the rest of the bounding box stays where it is and stays visible
		liftMask = selection.mask();
		transformedMask = null;
		if(liftMask != null) for(LookupPixel[][] grid : lifted) for(int row = 0 ; row < liftHeight ; row++) for(int col = 0 ; col < liftWidth ; col++) {

			if(!liftMask[row][col]) grid[row][col] = null;

		}

		LookupPixel[][] beneath = new LookupPixel[liftHeight][liftWidth];
		for(int row = 0 ; row < liftHeight ; row++) for(int col = 0 ; col < liftWidth ; col++) {

			int x = liftLeftX + col , y = liftBottomY + row;
			beneath[row][col] = liftMask == null || liftMask[row][col] ?
				liftedFrom.compositeLookupAtExcluding(x , y , liftedLayers) :
				liftedFrom.compositeLookupAt(x , y);

		}

		liftedFrom.writeToIndexTexture(liftLeftX , liftBottomY , liftWidth , liftHeight , beneath);

		//while a nonvisual layer is active the art is drawn from its own texture, so lifted visual layers must be taken out of that as well
		liftedFrom.hideFromUnderlay(liftLeftX , liftBottomY , liftWidth , liftHeight , liftedLayers , liftMask);

	}

	/**
	 * Pushes an event that removes the lifted region and writes {@code contents} at the place position, then selects the result.
	 */
	private void place(Editor editor , LookupPixel[][][] contents , boolean[][] contentsMask) {

		int width = contents[0][0].length;
		int height = contents[0].length;

		boolean overlapsArtboard =
			placeLeftX < liftedFrom.width() && placeLeftX + width > 0 &&
			placeBottomY < liftedFrom.height() && placeBottomY + height > 0;

		//dropping the contents entirely off the artboard does nothing
		if(!overlapsArtboard) {

			abandon();
			return;

		}

		//on the palette editor's canvas the event acts on its active layer, as it always has
		TransformRegionEvent event = liftedFrom instanceof PaletteArtboard && liftMask == null ?
			new TransformRegionEvent(liftedFrom , liftLeftX , liftBottomY , liftWidth , liftHeight , placeLeftX , placeBottomY , contents[0]) :
			new TransformRegionEvent(
				liftedFrom ,
				liftedLayers ,
				liftLeftX ,
				liftBottomY ,
				liftWidth ,
				liftHeight ,
				liftMask ,
				placeLeftX ,
				placeBottomY ,
				contents ,
				contentsMask
			);

		//the event refreshes both regions, which also restores the hidden pixels
		editor.eventPush(event);
		reselect(liftedFrom , event , placeLeftX , placeBottomY , contentsMask);
		endSession();

	}

	/**
	 * Selects what a paste or transform wrote, in the shape it was made in if it had one.
	 */
	private void reselect(Artboard artboard , PasteRegionEvent written , int placedLeftX , int placedBottomY , boolean[][] mask) {

		boolean[][] clipped = RegionMasks.clip(mask , placedLeftX , placedBottomY , written.leftX() , written.bottomY() , written.width() , written.height());

		if(clipped == null) {

			lasso.clear();
			box.set(artboard , written.leftX() , written.bottomY() , written.width() , written.height());
			selection = box;
			return;

		}

		box.clear();
		lasso.set(artboard , written.leftX() , written.bottomY() , written.width() , written.height() , clipped);
		selection = lasso;

	}

	private void copySelection(RegionClipboard clipboard , Layer[] layers) {

		if(layers.length == 0) return;
		clipboard.copy(
			selection.artboard() , selection.leftX() , selection.bottomY() , selection.width() , selection.height() , layers , selection.mask()
		);

	}

	private void deleteSelection(Editor editor , Layer[] layers) {

		Artboard artboard = selection.artboard();
		if(layers.length == 0 || !editable(editor.project() , artboard)) return;

		int leftX = selection.leftX();
		int bottomY = selection.bottomY();
		int width = selection.width();
		int height = selection.height();

		//on the palette editor's canvas the event acts on its active layer, as it always has
		if(artboard instanceof PaletteArtboard && selection.mask() == null) {

			LayerPixel[][] previous = artboard.getRegionOfLayerPixels(leftX , bottomY , width , height);
			editor.eventPush(new DeleteRegionEvent(artboard , leftX , bottomY , width , height , previous));

		} else editor.eventPush(new DeleteRegionEvent(artboard , layers , leftX , bottomY , width , height , selection.mask()));

	}

	/**
	 * Returns which layers the operations act on. The palette editor only ever acts on the active layer.
	 */
	private RegionLayerMode effectiveMode(CSSSProject project) {

		return project != null && project.paletteEditing() ? RegionLayerMode.ACTIVE_ONLY : layerMode;

	}

	/**
	 * Returns which layers copying, cutting, deleting, moving, scaling and rotating act on.
	 *
	 * @return The layer mode.
	 */
	public RegionLayerMode layerMode() {

		return layerMode;

	}

	/**
	 * Sets which layers copying, cutting, deleting, moving, scaling and rotating act on. Anything in progress keeps the layers it started
	 * with.
	 *
	 * @param mode the new layer mode
	 */
	public void layerMode(RegionLayerMode mode) {

		layerMode = java.util.Objects.requireNonNull(mode);

	}

	/**
	 * Returns the shape new selections are made in.
	 *
	 * @return The selection shape.
	 */
	public SelectionShape selectionShape() {

		return selectionShape;

	}

	/**
	 * Sets the shape new selections are made in. A selection that is already made is kept, but a lasso that isn't closed yet is
	 * discarded when switching to a rectangle.
	 *
	 * @param shape the new selection shape
	 */
	public void selectionShape(SelectionShape shape) {

		selectionShape = java.util.Objects.requireNonNull(shape);
		if(shape == SelectionShape.RECTANGLE) discardLassoRequested = true;

	}

	/**
	 * Returns whether a lasso has been started and isn't closed yet, in which case undo takes back its last point.
	 *
	 * @return {@code true} if a lasso is being made.
	 */
	public boolean lassoInProgress() {

		return lassoInProgress;

	}

	/**
	 * Takes the last point of the lasso being made back.
	 */
	public void undoLassoPoint() {

		lasso.undoPoint();
		lassoInProgress = lasso.inProgress();

	}

	/**
	 * Cancels whatever this brush is in the middle of, putting back anything it lifted. The selection itself is kept. Called when another
	 * brush is chosen and before undoing or redoing, so nothing is placed on top of a changed artboard.
	 */
	public void cancel() {

		abandon();

	}

	/**
	 * Makes the clipboard's contents follow the cursor the next time this brush updates, as if Ctrl + V was pressed. Anything this brush
	 * is in the middle of is cancelled first.
	 */
	public void floatClipboard() {

		floatRequested = true;

	}

	/**
	 * Ends the current session without placing anything, restoring lifted pixels to the artboard's image.
	 */
	private void abandon() {

		if((mode == Mode.MOVING || mode == Mode.TRANSFORMING) && !liftedFrom.isFreed()) {

			liftedFrom.refreshImage(liftLeftX , liftBottomY , liftWidth , liftHeight);

		}

		endSession();

	}

	private void endSession() {

		resetRender();
		liftedLayers = null;
		lifted = null;
		transformed = null;
		floatPreview = null;
		liftMask = null;
		transformedMask = null;
		liftedFrom = null;
		floatingOver = null;
		floatingProject = null;
		clearPendingScrolls();
		draggingPivot = false;
		transformBuilder.release();
		mode = Mode.IDLE;

	}

	private void clearPendingScrolls() {

		pendingScaleSteps.set(0);
		pendingAngleDegrees.set(0);

	}

	/**
	 * Called from the scroll callback. If a selection exists and Shift or Ctrl is held, the scroll is queued as a scale or rotate step and
	 * consumed.
	 *
	 * @param up {@code true} if the wheel was scrolled up
	 * @return {@code true} if this brush consumed the scroll, in which case the camera should not zoom.
	 */
	public boolean scroll(boolean up) {

		if(!acceptsScroll) return false;

		if(Control.PRELIM.pressed()) {

			//Shift as well turns by a degree
			int degrees = Control.PRELIM2.pressed() ? 1 : rotationStep.degrees();
			pendingAngleDegrees.addAndGet(up ? degrees : -degrees);

		}
		else if(Control.PRELIM2.pressed()) pendingScaleSteps.addAndGet(up ? 1 : -1);
		else return false;

		return true;

	}

	/*
	 * Shows the grids of stack on top of one another, the first at the bottom, so layers blend as they do on the artboard.
	 */
	private void showPreview(Editor editor , RegionPreview.Quad[] stack) {

		resetRender();
		render = new SelectionAreaRenders(CSSSProject.thePaletteShader() , editor.camera() , stack);

	}

	private void movePreview(Artboard artboard , int leftX , int bottomY) {

		placePreview(artboard.leftX() + leftX , artboard.bottomY() + bottomY);

	}

	/*
	 * Puts the preview's bottom left corner at the given world position. Position.moveTo centers the quad using integer division, so for an
	 * odd width or height it would leave the quad half a pixel off the pixel grid.
	 */
	private void placePreview(float worldLeftX , float worldBottomY) {

		render.moveCornerTo(worldLeftX , worldBottomY);

	}

	/**
	 * Moves the selection by the given number of pixels while nothing is lifted, taking the pivot with it.
	 *
	 * @param x pixels to move along the x axis
	 * @param y pixels to move along the y axis
	 */
	public void translate(int x , int y) {

		if(mode != Mode.IDLE) return;

		//the pivot goes with the selection
		int previousLeftX = selection.leftX() , previousBottomY = selection.bottomY();
		selection.translate(x , y);
		if(selection.active() && pivotArtboard == selection.artboard()) {

			pivotX += selection.leftX() - previousLeftX;
			pivotY += selection.bottomY() - previousBottomY;
			pivotLeftX = selection.leftX();
			pivotBottomY = selection.bottomY();

		}

	}

	/**
	 * Renders the selection's outline and the pivot crosshair while this brush is current.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 */
	public void renderBounder(SCNanoVGFrame frame) {

		//the selection is hidden while its contents are lifted or a paste is floating, since the preview shows where they go
		if(mode == Mode.IDLE || mode == Mode.SELECTING) selection.render(frame , worldUnitsPerScreenPixel);

		//the point the selection turns about is shown whenever there is a selection to turn
		if(selection.active() && (mode == Mode.IDLE || mode == Mode.TRANSFORMING)) {

			PivotCrosshair.render(frame , (float)(selection.artboard().leftX() + pivotX) , (float)(selection.artboard().bottomY() + pivotY) , worldUnitsPerScreenPixel);

		}

	}

	/**
	 * Renders only the selection's outline, for when another brush is current, such as a script brush that reads the selection. Nothing is
	 * drawn without a selection, while one is lifted, or once its artboard was removed.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 * @param editor the editor
	 */
	public void renderSelectionOutline(SCNanoVGFrame frame , Editor editor) {

		if(mode != Mode.IDLE || !selection.active() || !isLive(selection.artboard() , editor.project())) return;

		//this brush's update, which keeps the scale for the current zoom, doesn't run while another brush is current
		float originX = editor.screenToWorld(0 , 0 , screenToWorld)[0];
		selection.render(frame , Math.abs(editor.screenToWorld(1 , 0 , screenToWorld)[0] - originX));

	}

	/**
	 * Returns how far one notch of the scroll wheel turns the selection while Ctrl is held.
	 *
	 * @return The rotation step.
	 */
	public RotationStep rotationStep() {

		return rotationStep;

	}

	/**
	 * Sets how far one notch of the scroll wheel turns the selection while Ctrl is held.
	 *
	 * @param step the new rotation step
	 */
	public void rotationStep(RotationStep step) {

		rotationStep = java.util.Objects.requireNonNull(step);

	}

	/*
	 * Makes the pivot belong to the selection: it starts at the middle of a new selection.
	 */
	private void syncPivot() {

		if(
			pivotArtboard == selection.artboard() && pivotLeftX == selection.leftX() && pivotBottomY == selection.bottomY() &&
			pivotWidth == selection.width() && pivotHeight == selection.height()
		) return;

		pivotArtboard = selection.artboard();
		pivotLeftX = selection.leftX();
		pivotBottomY = selection.bottomY();
		pivotWidth = selection.width();
		pivotHeight = selection.height();
		pivotX = pivotLeftX + pivotWidth / 2.0;
		pivotY = pivotBottomY + pivotHeight / 2.0;

	}

	/*
	 * Whether the cursor is within the grab circle of the pivot.
	 */
	private boolean onPivot(Artboard artboard , float[] cursor) {

		double dx = cursor[0] - (artboard.leftX() + pivotX) , dy = cursor[1] - (artboard.bottomY() + pivotY);
		double reach = PivotCrosshair.GRAB_RADIUS * worldUnitsPerScreenPixel;
		return dx * dx + dy * dy <= reach * reach;

	}

	/*
	 * Moves the pivot to the half pixel nearest the cursor. Returns whether it moved.
	 */
	private boolean dragPivot(Artboard artboard , float[] cursor) {

		double x = Math.round((cursor[0] - artboard.leftX()) * 2) / 2.0;
		double y = Math.round((cursor[1] - artboard.bottomY()) * 2) / 2.0;
		if(x == pivotX && y == pivotY) return false;

		pivotX = x;
		pivotY = y;
		return true;

	}

	private static boolean[][] allSelected(int width , int height) {

		boolean[][] all = new boolean[height][width];
		for(boolean[] row : all) java.util.Arrays.fill(row , true);
		return all;

	}

	private static boolean isRectangle(boolean[][] mask) {

		for(boolean[] row : mask) for(boolean selected : row) if(!selected) return false;
		return true;

	}

	/**
	 * Returns the selection of this brush.
	 *
	 * @return The selection.
	 */
	public PixelSelection selection() {

		return selection;

	}

	private boolean editable(CSSSProject project , Artboard artboard) {

		//in the palette editor artboards are only selected and copied from, and only the palette is edited
		if(project != null && project.paletteEditing() && !(artboard instanceof PaletteArtboard)) return false;

		//hidden layers are edited along with the others when acting on all unlocked layers
		if(effectiveMode(project) == RegionLayerMode.ALL_UNLOCKED) return effectiveMode(project).layersOf(artboard).length != 0;

		Layer layer = artboard.activeLayer();
		return !layer.locked() && !layer.hiding();

	}

	/**
	 * Returns the pixel of {@code artboard} under the cursor. The result may be outside the artboard.
	 */
	private static int[] pixelUnder(Artboard artboard , float[] cursor) {

		return new int[] {
			(int)Math.floor(cursor[0] - artboard.leftX()) ,
			(int)Math.floor(cursor[1] - artboard.bottomY())
		};

	}

	/**
	 * Puts the corner of {@code artboard} nearest the cursor in {@code out}, from {@code (0 , 0)} to the artboard's size. The corner may
	 * be on the border when the cursor is off the artboard.
	 */
	private static void cornerUnder(Artboard artboard , float[] cursor , int[] out) {

		out[0] = Math.max(0 , Math.min(Math.round(cursor[0] - artboard.leftX()) , artboard.width()));
		out[1] = Math.max(0 , Math.min(Math.round(cursor[1] - artboard.bottomY()) , artboard.height()));

	}

	private static Artboard artboardUnder(CSSSProject project , float[] cursor) {

		if(project == null) return null;

		Artboard[] under = {null};
		project.forEachArtboardInScene(artboard -> {

			boolean inside =
				cursor[0] >= artboard.leftX() && cursor[0] < artboard.rightX() &&
				cursor[1] >= artboard.bottomY() && cursor[1] < artboard.topY();

			if(under[0] == null && inside) under[0] = artboard;

		});

		return under[0];

	}

	private static boolean isLive(Artboard artboard , CSSSProject project) {

		if(project == null || artboard.isFreed()) return false;

		boolean[] found = {false};
		project.forEachArtboardInScene(x -> found[0] |= x == artboard);
		return found[0];

	}

}
