/**
 *
 */
package cs.csss.editor.brush;

import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;

import org.joml.Vector2f;

import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.NewControlPointEvent;
import cs.csss.editor.event.TransferLineEvent;
import cs.csss.editor.line.Line;
import cs.csss.editor.line.PointLine;
import cs.csss.engine.Control;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Brush for various lines. Dragging with {@link Control#ARTBOARD_INTERACT} draws a new line of the chosen kind. With
 * {@link Control#MOVE_SELECTION_AREA}, dragging an endpoint or control point moves it, dragging the active line's middle handle moves the
 * line, clicking another line makes it active, and clicking elsewhere adds a control point to an active bezier line or curve.
 */
public class LinesBrush extends CSSSObjectBrush<Line> {

	private boolean canUse = false;
	private byte endpoint = -1;
	private int controlPoint = -1;
	//whether the current left drag started a new line; a drag that started off the artboard must not move the previous line's endpoint
	private boolean draggingNewLine = false;

	private final int[] cursorPixel = new int[2];

	/**
	 * Creates a lines brush.
	 *
	 * @param initialCreatableObjects names of the kinds of lines and how to make each
	 */
	public LinesBrush(Map<String, Supplier<Line>> initialCreatableObjects) {

		super("Draws the selected kind of line. Right drag endpoints and control points to move them, or right click a line to pick it." , true , initialCreatableObjects);

	}

	@Override public CSSSEvent use(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		canUse = false;
		editor.revealObject(editor.activeLine());
		return new TransferLineEvent(artboard, editor.activeLine());

	}

	@Override public boolean canUse(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		return canUse;

	}

	@Override public void update(Artboard artboard, Editor editor) {

		float[] cursor = editor.cursorCoords();

		Line activeLine = editor.activeLine();

		if(artboard == null || !editor.cursorInBoundsForBrush() || !artboard.isCursorInBounds(cursor)) {

			endpoint = -1;
			controlPoint = -1;
			draggingNewLine = false;
			return;

		}

		Layer layer = artboard.activeLayer();
		if(activeLine != null && !layer.containsLine(activeLine)) activeLine = null;

		Control dragNewLine = Control.ARTBOARD_INTERACT;
		Control moveExistingLine = Control.MOVE_SELECTION_AREA;

		artboard.worldToPixelIndices(cursor[0] , cursor[1] , cursorPixel);
		int x = cursorPixel[0] , y = cursorPixel[1];

		//drag out a new line
		if(dragNewLine.pressed()) {

			if(dragNewLine.struck()) {

				draggingNewLine = false;
				if(layer.locked() || layer.hiding()) return;

				Line created = activeDescriptor().get();
				if(created == null) return;
				editor.activeLine(activeLine = created);
				canUse = true;
				draggingNewLine = true;
				activeLine.setEndpoint1(artboard, x , y);
				activeLine.setEndpoint2(artboard, x , y);
				activeLine.reset(artboard , layer);

			} else if(draggingNewLine && activeLine != null) {

				if(activeLine.endpoint2X() == x && activeLine.endpoint2Y() == y) return;
				activeLine.setEndpoint2(artboard, x , y);
				activeLine.reset(artboard , layer);

			}

		}
		//grab endpoints and move them around
		else if (moveExistingLine.struck()) {

			draggingNewLine = false;
			endpoint = -1;
			//a control point left over from the last move would otherwise be used on whatever line is grabbed next
			controlPoint = -1;
			if(layer.locked()) return;

			grab(artboard , layer , editor , activeLine , cursor , x , y);

		} else if (moveExistingLine.pressed() && activeLine != null) {

			if(endpoint == 1) {

				if(activeLine.endpoint1X() == x && activeLine.endpoint1Y() == y) return;
				activeLine.setEndpoint1(artboard, x , y);
				activeLine.reset(artboard , layer);

			} else if(endpoint == 2) {

				if(activeLine.endpoint2X() == x && activeLine.endpoint2Y() == y) return;
				activeLine.setEndpoint2(artboard, x , y);
				activeLine.reset(artboard , layer);

			} else if (endpoint == -2) {

				activeLine.moveTo(artboard, x , y);

			//the point added on the click is added by an event, so it may not be there yet
			} else if(controlPoint != -1 && activeLine instanceof PointLine asPoints && controlPoint < asPoints.numberControlPoints()) {

				Vector2f point = asPoints.controlPoint(controlPoint);
				if((int)point.x == x && (int)point.y == y) return;
				point.set(x , y);
				asPoints.reset(artboard , layer);

			}

		}

		activeLine = editor.activeLine();
		if(activeLine != null && layer.containsLine(activeLine)) drawEndpointBoxes(artboard , editor , activeLine);

	}

	/*
	 * Works out what a right click grabs, in order: an endpoint of any line, a control point of the active line, the active line's middle
	 * handle, another line under the cursor, or else a new control point for the active line if it takes them.
	 */
	private void grab(Artboard artboard , Layer layer , Editor editor , Line activeLine , float[] cursor , int x , int y) {

		for(int i = 0 ; i < layer.numberLines() ; i++) {

			Line line = layer.line(i);
			if(line.endpoint1X() == x && line.endpoint1Y() == y) endpoint = 1;
			else if(line.endpoint2X() == x && line.endpoint2Y() == y) endpoint = 2;
			else continue;

			if(line != activeLine) {

				editor.activeLine(line);
				editor.revealObject(line);

			}

			return;

		}

		if(activeLine instanceof PointLine asPoints) {

			int i = 0;
			for(Iterator<Vector2f> points = asPoints.controlPoints() ; points.hasNext() ; i++) {

				Vector2f next = points.next();
				if((int)next.x() == x && (int)next.y() == y) {

					controlPoint = i;
					return;

				}

			}

		}

		if(activeLine != null && editor.activeLineBounder().inMiddleMover(cursor[0] , cursor[1])) {

			endpoint = -2;
			return;

		}

		for(int i = layer.numberLines() - 1 ; i >= 0 ; i--) {

			Line line = layer.line(i);
			if(line == activeLine || !line.pixels().covers(x , y , 1)) continue;
			editor.activeLine(line);
			editor.revealObject(line);
			return;

		}

		if(activeLine instanceof PointLine asPoints) {

			controlPoint = asPoints.numberControlPoints();
			editor.eventPush(new NewControlPointEvent(artboard , asPoints , x , y));

		}

	}

	private void drawEndpointBoxes(Artboard artboard , Editor editor , Line active) {

		editor.pushNanoRenderCallback(nanoFrame -> {

			float worlde1x = artboard.artboardXToWorldX(active.endpoint1X());
			float worlde1y = artboard.artboardYToWorldY(active.endpoint1Y());
			float worlde2x = artboard.artboardXToWorldX(active.endpoint2X());
			float worlde2y = artboard.artboardYToWorldY(active.endpoint2Y());

			nanoFrame
				.newPath()
				.rectangle(worlde1x, worlde1y , 1, 1)
				.strokeColor(0xff00ff)
				.stroke()
				.closePath();

			nanoFrame
				.newPath()
				.rectangle(worlde2x, worlde2y, 1, 1)
				.strokeColor(0xff00ff)
				.stroke()
				.closePath();

			//draw control points
			if(active instanceof PointLine asPoints) {

				for(Iterator<Vector2f> controls = asPoints.controlPoints() ; controls.hasNext() ; ) {

					Vector2f x = controls.next();
					nanoFrame
						.newPath()
						.rectangle(artboard.artboardXToWorldX((int)x.x()) , artboard.artboardYToWorldY((int)x.y()) , 1 , 1)
						.strokeColor(0xff0000ff)
						.stroke()
						.closePath();

				}

			}

		});

	}

}
