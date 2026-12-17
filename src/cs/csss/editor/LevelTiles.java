package cs.csss.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.event.TileMapEditEvent;
import cs.csss.engine.Control;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.LevelMap;
import cs.csss.project.TileLibrary;
import cs.csss.ui.menus.Dialogue;
import net.ss.tiles.LoadedTileSet;
import net.ss.tiles.TileSets;
import net.ss.tiles.map.EditBatch;
import net.ss.tiles.map.EditSink;
import net.ss.tiles.map.TileBrush;
import net.ss.tiles.map.TileLayer;
import net.ss.tiles.ui.MapPlacement;
import net.ss.tiles.ui.TilesOverlay;
import net.ss.tiles.ui.TilesPanel;
import net.ss.tiles.ui.TilesPanelHost;
import sc.core.SCShutDown;
import sc.core.graphics.nanovg.SCNanoVGFrame;
import sc.core.ui.SCNuklear;

/**
 * The Level Tiles panel and what goes with it: the STEEL's Tiles {@link TilesPanel} showing the current artboard's level, the brush that
 * paints it, the overlay drawn over it, and the sink that applies the panel's and the brush's changes and makes them undoable.
 *
 * <p>
 * 	The level shown is the current artboard's (a shallow copy's source's). Switching artboards switches the panel to that level, keeping the
 * 	brush's mode and selection. An artboard with no level shows a Make Level button.
 * </p>
 * <p>
 * 	<b>Threads:</b> the brush and the overlay run on the render thread. Changes are applied on the render thread, where tiles are drawn into
 * 	layers, immediately if they come from there.
 * </p>
 */
final class LevelTiles implements TilesPanelHost , SCShutDown {

	private final Editor editor;
	private final Engine engine;
	private final TilesPanel panel;
	private final TilesOverlay overlay = new TilesOverlay();
	private final MapPlacement placement = new MapPlacement();
	private final TilesOverlay.View view = new TilesOverlay.View();
	private final int[] windowSize = new int[2];
	private final float[] corner0 = new float[2] , corner1 = new float[2] , pixel = new float[2];

	//the project whose library the panel shows, and the level it edits
	private CSSSProject project;
	private volatile LevelMap level;

	//the batches of the stroke in progress, made one undo step when it ends; render thread only
	private final List<EditBatch> stroke = new ArrayList<>();
	private LevelMap strokeLevel;

	private final EditSink sink = this::submit;

	/**
	 * Creates the panel, hidden.
	 *
	 * @param editor the editor
	 * @param engine the engine, for dialogues
	 * @param nuklear the Nuklear factory
	 * @param leftX supplier of the panel's left edge
	 * @param topY supplier of the panel's top edge
	 * @param width supplier of the panel's width
	 * @param height supplier of the panel's height
	 */
	LevelTiles(Editor editor , Engine engine , SCNuklear nuklear , IntSupplier leftX , IntSupplier topY , IntSupplier width , IntSupplier height) {

		this.editor = editor;
		this.engine = engine;
		placement.yUp = true;
		panel = new TilesPanel(nuklear , "Level Tiles" , new TileSets() , null , null , this , leftX , topY , width , height);

	}

	/** @return the panel */
	TilesPanel panel() {

		return panel;

	}

	/** @return whether a stroke is in progress, during which the current artboard mustn't change */
	boolean stroking() {

		TileBrush brush = panel.brush();
		return brush != null && brush.stroking();

	}

	/**
	 * Follows the current project and artboard, switching the panel to the current level. Runs every update while the panel shows.
	 *
	 * @param current the current artboard, or {@code null}
	 */
	@RenderThreadOnly void follow(Artboard current) {

		CSSSProject now = editor.project();
		if(now != project) {

			project = now;
			level = null;
			panel.map(null , null);
			panel.sets(now == null ? new TileSets() : now.tileLibrary().sets());

		}

		if(now == null) return;
		Artboard board = current == null ? null : now.levelArtboard(current);
		LevelMap shown = board == null ? null : board.levelMap();
		if(shown != level) show(shown);

	}

	@RenderThreadOnly private void show(LevelMap shown) {

		level = shown;
		if(shown == null) panel.map(null , null);
		else panel.map(shown.map() , new TileBrush(shown.map() , sink));

	}

	/**
	 * Passes the cursor and buttons to the brush. Runs as the Tiles brush's update.
	 */
	@RenderThreadOnly void updateBrush() {

		LevelMap level = this.level;
		TileBrush brush = panel.brush();
		if(level == null || brush == null) return;

		TileLayer layer = level.map().layer(brush.layer());
		if(layer == null) {

			brush.update(0 , 0 , false , false);
			return;

		}

		int[] cells = level.cells(layer);
		brush.bounds(0 , 0 , cells[0] - 1 , cells[1] - 1);
		place(level.artboard());
		float[] cursor = editor.cursorCoords();
		int column = placement.column(layer , cursor[0]) , row = placement.row(layer , cursor[1]);
		boolean over = editor.cursorInBoundsForBrush();
		brush.update(column , row , over && Control.ARTBOARD_INTERACT.pressed() , over && Control.MOVE_SELECTION_AREA.pressed());

	}

	/**
	 * Draws the grid and the brush's preview over the current level.
	 *
	 * @param frame a NanoVG frame in world coordinates
	 */
	@RenderThreadOnly void render(SCNanoVGFrame frame) {

		LevelMap level = this.level;
		TileBrush brush = panel.brush();
		if(level == null || brush == null) return;

		TileLayer layer = level.map().layer(brush.layer());
		if(layer == null) return;

		place(level.artboard());
		editor.windowDimensions(windowSize);
		editor.screenToWorld(0 , 0 , corner0);
		editor.screenToWorld(windowSize[0] , windowSize[1] , corner1);
		editor.screenToWorld(1 , 0 , pixel);
		view.set(corner0[0] , corner0[1] , corner1[0] , corner1[1]);

		float[] cursor = editor.cursorCoords();
		int column = placement.column(layer , cursor[0]) , row = placement.row(layer , cursor[1]);
		float worldPerPixel = Math.abs(pixel[0] - corner0[0]);
		overlay.render(frame , brush , layer , placement , view , worldPerPixel , column , row , editor.cursorInBoundsForBrush());

	}

	private void place(Artboard board) {

		placement.originX = board.leftX();
		placement.originY = board.topY();

	}

	// ---- the sink ----

	private void submit(EditBatch batch) {

		LevelMap target = level;
		if(target == null) return;
		editor.rendererPost(() -> applyAndRecord(target , batch));

	}

	@RenderThreadOnly private void applyAndRecord(LevelMap target , EditBatch batch) {

		if(batch.stroke() == 0) {

			if(target.apply(batch) && !batch.isEmpty()) editor.eventPush(new TileMapEditEvent(target , List.of(batch)));
			return;

		}

		//a stroke whose level changed part way through ends where it was
		if(strokeLevel != null && strokeLevel != target) endStroke();
		strokeLevel = target;
		if(!batch.isEmpty() && target.apply(batch)) stroke.add(batch);
		if(batch.endsStroke()) endStroke();

	}

	@RenderThreadOnly private void endStroke() {

		if(!stroke.isEmpty()) editor.eventPush(new TileMapEditEvent(strokeLevel , stroke));
		stroke.clear();
		strokeLevel = null;

	}

	// ---- TilesPanelHost ----

	@Override public int imageTexture(LoadedTileSet set , int image) {

		CSSSProject project = this.project;
		TileLibrary.Entry entry = project == null ? null : project.tileLibrary().entry(set);
		TileLibrary.Image loaded = entry == null ? null : entry.image(image);
		return loaded == null ? 0 : loaded.texture();

	}

	@Override public EditSink sink() {

		return sink;

	}

	@Override public void startRenameLayer(TileLayer layer) {

		LevelMap level = this.level;
		if(level != null) engine.startRenameLevelLayer(level , layer , sink);

	}

	@Override public boolean dialogueOpen() {

		return Dialogue.numberOpenDialogues() > 0;

	}

	@Override public boolean loadsSets() {

		return true;

	}

	@Override public void startLoadSet() {

		engine.startLoadTileSet();

	}

	@Override public void startUnloadSet(LoadedTileSet set) {

		engine.startUnloadTileSet(set);

	}

	@Override public String makeMapLabel() {

		return editor.currentArtboard() == null ? null : "Make Level On Current Artboard";

	}

	@Override public void startMakeMap() {

		Artboard current = editor.currentArtboard();
		CSSSProject project = editor.project();
		if(current == null || project == null) return;
		editor.eventPush(new cs.csss.editor.event.MakeLevelEvent(project , project.levelArtboard(current)));

	}

	@Override public void shutDown() {

		panel.shutDown();
		stroke.clear();
		strokeLevel = null;
		level = null;
		project = null;

	}

	@Override public boolean isFreed() {

		return panel.isFreed();

	}

}
