/**
 *
 */
package cs.csss.editor.brush;

import java.util.Map;
import java.util.function.Supplier;

import cs.csss.editor.ActiveItemBounder;
import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.TransferShapeEvent;
import cs.csss.editor.shape.Shape;
import cs.csss.engine.Control;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Brush used to create and edit shapes. Dragging with {@link Control#ARTBOARD_INTERACT} draws a new shape of the chosen kind from corner to
 * corner, into the active layer. With {@link Control#MOVE_SELECTION_AREA}, dragging the active shape's side handles resizes it, dragging
 * its middle handle moves it, and clicking another shape makes that shape active.
 *
 * <p>
 * 	Shapes draw into their layer's pixels as they change, see {@link cs.csss.editor.LiveObject}. Brushes update on the render thread, so
 * 	shapes are redrawn here directly.
 * </p>
 */
public class ShapesBrush extends CSSSObjectBrush<Shape> {

	private boolean readyToUse = false , isPopupOn = false;

	//the shape being dragged out, the artboard it is on, and the pixel the drag began at
	private Shape active = null;
	private Artboard activeArtboard = null;
	private boolean draggingNew = false;
	private int anchorX , anchorY;

	//the part of the active shape being dragged, and the cursor and box when the drag began
	private ClickedSide clickedSide = ClickedSide.NONE;
	private int grabX , grabY , grabLeft , grabBottom , grabRight , grabTop;

	private final int[] cursorPixel = new int[2];

	/**
	 * Creates a new shape brush from the given map of creatable objects.
	 *
	 * @param initialShapes map of {@code String} identifiers and {@link Supplier}s of {@link Shape} used to create shapes.
	 */
	public ShapesBrush(Map<String , Supplier<Shape>> initialShapes) {

		super("Draws the selected shape into the active layer. Right drag the active shape's handles to resize or move it." , true , initialShapes);

	}

	@Override public CSSSEvent use(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		readyToUse = false;
		Shape transfer = active;
		Artboard transferTo = activeArtboard;
		active = null;
		activeArtboard = null;
		editor.activeShape(transfer);
		editor.revealObject(transfer);
		return new TransferShapeEvent(transferTo , transfer);

	}

	@Override public boolean canUse(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		return readyToUse;

	}

	@Override public void update(Artboard artboard , Editor editor) {

		if(artboard == null || !editor.cursorInBoundsForBrush()) return;

		float[] cursor = editor.cursorCoords();
		artboard.worldToPixelIndices(cursor[0] , cursor[1] , cursorPixel);
		Layer layer = artboard.activeLayer();

		Control dragNewShape = Control.ARTBOARD_INTERACT , moveExistingShape = Control.MOVE_SELECTION_AREA;

		//make a new shape
		if(dragNewShape.struck()) {

			draggingNew = false;
			if(artboard.isShallowCopy()) {

				aliasNotification(editor);
				return;

			}

			if(layer.locked() || layer.hiding() || !artboard.isCursorInBounds(cursor)) return;

			draggingNew = true;
			activeArtboard = artboard;
			anchorX = cursorPixel[0];
			anchorY = cursorPixel[1];

		} else if(dragNewShape.pressed() && draggingNew && artboard == activeArtboard) updateDragNewShape(artboard , layer);
		//if the user struck and released in a two frame window, active will be null.
		else if(dragNewShape.released() && draggingNew) {

			draggingNew = false;
			if(active != null) readyToUse = true;

		}

		//edit or pick an existing shape
		if(moveExistingShape.struck()) {

			clickedSide = ClickedSide.NONE;
			if(!layer.locked()) selectClickedSide(artboard , layer , editor , cursor);

		} else if(moveExistingShape.pressed() && clickedSide != ClickedSide.NONE) dragSide(artboard , layer , editor);
		else if (moveExistingShape.released()) clickedSide = ClickedSide.NONE;

	}

	private void aliasNotification(Editor editor) {

		if(isPopupOn) return;
		editor.startDetailedNotification(
			"Cannot Create Shape" ,
			"This artboard is an alias, which means it is a copy of another artboard.\n" +
			"Shapes can only be created on nonalias artboards.\nPlace the shape on the artboard this artboard aliases." ,
			() -> isPopupOn = false
		);

		isPopupOn = true;

	}

	private void updateDragNewShape(Artboard artboard , Layer layer) {

		int left = Math.min(anchorX , cursorPixel[0]) , bottom = Math.min(anchorY , cursorPixel[1]);
		int width = Math.abs(cursorPixel[0] - anchorX) + 1 , height = Math.abs(cursorPixel[1] - anchorY) + 1;

		//the shape is made once the cursor leaves the pixel the drag began at
		if(active == null) {

			if(width == 1 && height == 1) return;
			active = activeDescriptor().get();
			if(active == null) return;

		} else if(active.leftX() == left && active.bottomY() == bottom && active.shapeWidth() == width && active.shapeHeight() == height) return;

		active.bounds(left , bottom , width , height);
		active.reset(artboard , layer);

	}

	private void selectClickedSide(Artboard artboard , Layer layer , Editor editor , float[] cursor) {

		Shape editorActive = editor.activeShape();
		if(editorActive != null && !layer.containsShape(editorActive)) editorActive = null;

		if(editorActive != null) {

			ActiveItemBounder bounder = editor.activeShapeBounder();
			if(bounder.inLeftSideMover(cursor[0], cursor[1])) clickedSide = ClickedSide.LEFT;
			else if(bounder.inTopSideMover(cursor[0], cursor[1])) clickedSide = ClickedSide.TOP;
			else if(bounder.inRightSideMover(cursor[0], cursor[1])) clickedSide = ClickedSide.RIGHT;
			else if(bounder.inBottomSideMover(cursor[0], cursor[1])) clickedSide = ClickedSide.BOTTOM;
			else if(bounder.inMiddleMover(cursor[0], cursor[1])) clickedSide = ClickedSide.MIDDLE;

		}

		//not on a handle, so the click picks the newest shape under the cursor, which can be moved by dragging right away
		if(clickedSide == ClickedSide.NONE) {

			Shape clicked = shapeAt(layer , cursorPixel[0] , cursorPixel[1]);
			if(clicked == null) return;
			if(clicked != editor.activeShape()) {

				editor.activeShape(clicked);
				editor.revealObject(clicked);

			}

			editorActive = clicked;
			clickedSide = ClickedSide.MIDDLE;

		}

		grabX = cursorPixel[0];
		grabY = cursorPixel[1];
		grabLeft = editorActive.leftX();
		grabBottom = editorActive.bottomY();
		grabRight = editorActive.rightX();
		grabTop = editorActive.topY();

	}

	//moves the grabbed side, or the whole shape, as far as the cursor moved since the drag began
	private void dragSide(Artboard artboard , Layer layer , Editor editor) {

		Shape shape = editor.activeShape();
		if(shape == null || !layer.containsShape(shape)) {

			clickedSide = ClickedSide.NONE;
			return;

		}

		int dx = cursorPixel[0] - grabX , dy = cursorPixel[1] - grabY;
		int left = grabLeft , bottom = grabBottom , right = grabRight , top = grabTop;

		switch(clickedSide) {
			case LEFT -> left = Math.min(grabLeft + dx , grabRight - 1);
			case RIGHT -> right = Math.max(grabRight + dx , grabLeft + 1);
			case BOTTOM -> bottom = Math.min(grabBottom + dy , grabTop - 1);
			case TOP -> top = Math.max(grabTop + dy , grabBottom + 1);
			case MIDDLE -> {

				left += dx;
				right += dx;
				bottom += dy;
				top += dy;

			}
			case NONE -> throw new IllegalStateException();
		}

		if(shape.leftX() == left && shape.bottomY() == bottom && shape.rightX() == right && shape.topY() == top) return;

		shape.bounds(left , bottom , right - left , top - bottom);
		shape.reset(artboard , layer);

	}

	/**
	 * Returns the newest shape of {@code layer} whose box contains the given pixel, or {@code null} if none does.
	 */
	private static Shape shapeAt(Layer layer , int x , int y) {

		for(int i = layer.numberShapes() - 1 ; i >= 0 ; i--) if(layer.shape(i).boxContains(x , y)) return layer.shape(i);
		return null;

	}

	private enum ClickedSide {

		LEFT , TOP , RIGHT , BOTTOM , MIDDLE , NONE;

	}

}
