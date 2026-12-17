package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.nk_fill_rect;
import static org.lwjgl.nuklear.Nuklear.nk_label;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_rgba;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_tooltip;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_mouse_clicked;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_MOVABLE;
import static sc.core.ui.SCUIConstants.UI_TITLED;

import java.util.List;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkCommandBuffer;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkRect;

import cs.csss.engine.Engine;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;
import net.ss.tiles.Direction;
import net.ss.tiles.Terrain;
import net.ss.tiles.TerrainCoverage;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The coverage chart of the terrain selected in a {@link TerrainEditorMenu}: the 47 shapes a terrain can need (CTST spec §3.7.2), each drawn
 * as a 3 × 3 picture. The middle cell is the tile; around it, cells in the terrain's color are the terrain itself, gray cells are anything
 * else, and a blank corner doesn't matter, because the corner rule ignores it. A red border marks a shape no tile with a weight above 0
 * fits, and a yellow one the shapes the selected terrain tile fits.
 *
 * <p>
 * 	Clicking a shape some tile fits selects that tile, and clicking again cycles through the others. Clicking a shape no tile fits gives the
 * 	selected terrain tile that shape, through the terrain editor's undoable change.
 * </p>
 */
public class TerrainCoverageMenu extends Dialogue {

	private static final int WIDTH = 470 , HEIGHT = 600;

	//a shape's square, and the cells and gaps of its 3 x 3 picture
	private static final int SHAPE = 48 , CELL = 12 , GAP = 2;

	//the 3 x 3 picture, row by row, as Direction ordinals, -1 for the middle
	private static final int[] GRID = {7 , 0 , 1 , 6 , -1 , 2 , 5 , 4 , 3};
	private static final String[] DIRECTION_NAMES = {"north" , "north-east" , "east" , "south-east" , "south" , "south-west" , "west" , "north-west"};

	private final TerrainEditorMenu owner;
	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final TileSet set;
	private volatile boolean finished = false;

	//per shape, the tiles with a weight above 0 that fit it; reused each frame
	private final int[] covering = new int[TerrainCoverage.shapes().size()];
	private final StringBuilder label = new StringBuilder(160);

	private NkRect region = NkRect.calloc() , bounds = NkRect.calloc() , cell = NkRect.calloc();
	private NkColor
		own = NkColor.calloc() ,
		ownDim = NkColor.calloc() ,
		other = NkColor.calloc() ,
		background = NkColor.calloc() ,
		middle = NkColor.calloc() ,
		coveredBorder = NkColor.calloc() ,
		missingBorder = NkColor.calloc() ,
		selectedBorder = NkColor.calloc();

	/**
	 * Opens the coverage chart beside the terrain editor.
	 *
	 * @param owner the terrain editor whose selected terrain and tile this follows
	 * @param nuklear the Nuklear factory
	 * @param set the terrain editor's tile set
	 */
	TerrainCoverageMenu(TerrainEditorMenu owner , SCNuklear nuklear , TileSet set) {

		this.owner = owner;
		this.nuklear = nuklear;
		this.set = set;

		//to the right of the centered terrain editor when there's room
		int x = Math.max(0 , Math.min(nuklear.windowWidth() - WIDTH , (nuklear.windowWidth() + TerrainEditorMenu.WIDTH) / 2 + 8));
		ui = new SCUserInterface(nuklear , "Terrain Coverage" , x , Math.max(0 , (nuklear.windowHeight() - HEIGHT) / 2) , WIDTH , HEIGHT);
		ui.flags = UI_TITLED|UI_BORDERED|UI_MOVABLE;

		SCDynamicRow top = ui.new SCDynamicRow(28);
		top.new SCButton("Close" , this::finish);

		ui.attachedLayout(this::layout);

		nk_rgba(0x55 , 0x55 , 0x5a , 0xff , other);
		nk_rgba(0x1e , 0x1e , 0x22 , 0xff , background);
		nk_rgba(0xff , 0xff , 0xff , 0xff , middle);
		nk_rgba(0x70 , 0x70 , 0x78 , 0xff , coveredBorder);
		nk_rgba(0xe0 , 0x30 , 0x30 , 0xff , missingBorder);
		nk_rgba(0xf0 , 0xd0 , 0x30 , 0xff , selectedBorder);

	}

	/**
	 * Returns whether this chart has closed.
	 *
	 * @return Whether this chart has closed.
	 */
	boolean isFinished() {

		return finished;

	}

	private void layout(NkContext context) {

		if(finished) return;
		if(owner.isFinished()) {

			finish();
			return;

		}

		Terrain terrain = owner.coverageTerrain();
		if(terrain == null) {

			wrap(context , "Select a terrain in the terrain editor.");
			return;

		}

		Terrain.TerrainTile selected = owner.selectedTerrainTile(terrain);
		List<Integer> shapes = TerrainCoverage.shapes();

		int coveredShapes = 0;
		for(int i = 0 ; i < covering.length ; i++) {

			covering[i] = 0;
			for(Terrain.TerrainTile tile : terrain.tiles()) if(tile.weight() > 0 && TerrainCoverage.fits(terrain , tile , shapes.get(i))) covering[i]++;
			if(covering[i] > 0) coveredShapes++;

		}

		int color = terrain.color();
		nk_rgba(color >>> 24 , color >>> 16 & 0xff , color >>> 8 & 0xff , 0xff , own);
		nk_rgba(color >>> 24 , color >>> 16 & 0xff , color >>> 8 & 0xff , 0x70 , ownDim);

		label.setLength(0);
		label.append(terrain.name()).append(": ").append(coveredShapes).append(" of ").append(shapes.size()).append(" shapes covered");
		nk_layout_row_dynamic(context , 20 , 1);
		nk_label(context , label , TEXT_LEFT|TEXT_CENTERED);

		wrap(context , "Each square is a shape. The middle cell is the tile and the 8 around it are its neighbors.");
		wrap(context , "Terrain color: this terrain. Gray: anything else, empty or another terrain. Blank corner: doesn't matter.");
		wrap(context , "Red border: no tile with a weight above 0 has this shape, so painting uses the closest tile and Level Tiles marks the cell.");

		if(selected == null) wrap(context , "Click a shape to select a tile that has it. Select a tile in the terrain editor to give it a red shape.");
		else {

			EnvironmentTile authored = set.tileById(selected.tileId());
			label.setLength(0);
			label.append("Yellow border: shapes ").append(authored == null ? "the selected tile" : authored.name()).append(" has. Click a red shape to give it that shape.");
			wrap(context , label);

		}

		nk_window_get_content_region(context , region);
		float spacing = context.style().window().spacing().x();
		int perRow = Math.max(1 , (int) ((region.w() + spacing) / (SHAPE + spacing)));
		NkCommandBuffer canvas = nk_window_get_canvas(context);

		for(int i = 0 ; i < covering.length ; i++) {

			if(i % perRow == 0) nk_layout_row_static(context , SHAPE , SHAPE , perRow);

			int shape = shapes.get(i);
			nk_widget_bounds(context , bounds);

			//both must be asked before the widget is laid out
			boolean clicked = nk_widget_is_mouse_clicked(context , NK_BUTTON_LEFT);
			if(nk_widget_is_hovered(context)) nk_tooltip(context , tooltip(terrain , shape));

			nk_spacer(context);
			boolean fitsSelected = selected != null && TerrainCoverage.fits(terrain , selected , shape);
			draw(canvas , shape , covering[i] > 0 , fitsSelected);

			if(clicked) click(terrain , selected , shape);

		}

	}

	private void draw(NkCommandBuffer canvas , int shape , boolean covered , boolean fitsSelected) {

		nk_fill_rect(canvas , bounds , 3 , background);

		float size = 3 * CELL + 2 * GAP;
		float left = bounds.x() + (bounds.w() - size) / 2 , top = bounds.y() + (bounds.h() - size) / 2;
		for(int row = 0 ; row < 3 ; row++) for(int column = 0 ; column < 3 ; column++) {

			int d = GRID[row * 3 + column];
			cell.set(left + column * (CELL + GAP) , top + row * (CELL + GAP) , CELL , CELL);

			if(d < 0) {

				nk_fill_rect(canvas , cell , 0 , covered ? own : ownDim);
				nk_stroke_rect(canvas , cell , 0 , 1 , middle);
				continue;

			}

			boolean isOwn = (shape >> d & 1) == 1;
			//a corner beside an edge that isn't the terrain's is ignored by the corner rule, so it is left blank
			if(!isOwn && !counted(shape , d)) continue;
			nk_fill_rect(canvas , cell , 0 , isOwn ? covered ? own : ownDim : other);

		}

		nk_stroke_rect(canvas , bounds , 3 , 2 , fitsSelected ? selectedBorder : covered ? coveredBorder : missingBorder);

	}

	//whether the corner rule counts neighbor d of a shape
	private static boolean counted(int shape , int d) {

		Direction direction = Direction.of(d);
		if(!direction.isCorner()) return true;
		return (shape >> direction.edgeBefore().ordinal() & 1) == 1 && (shape >> direction.edgeAfter().ordinal() & 1) == 1;

	}

	private CharSequence tooltip(Terrain terrain , int shape) {

		label.setLength(0);
		label.append("This terrain to the ");
		boolean any = false;
		for(int d = 0 ; d < 8 ; d++) if((shape >> d & 1) == 1) {

			if(any) label.append(", ");
			label.append(DIRECTION_NAMES[d]);
			any = true;

		}

		if(!any) {

			label.setLength(0);
			label.append("No neighbor of this terrain (an island)");

		}

		label.append(". ");
		int start = label.length();
		boolean weighted = false;
		for(Terrain.TerrainTile tile : terrain.tiles()) if(TerrainCoverage.fits(terrain , tile , shape)) {

			label.append(label.length() == start ? "Tiles: " : ", ");
			EnvironmentTile authored = set.tileById(tile.tileId());
			if(authored == null) label.append("tile ").append(tile.tileId());
			else label.append(authored.name());
			if(tile.weight() == 0) label.append(" (weight 0)");
			else weighted = true;

		}

		if(label.length() == start) label.append("Missing: no tile has this shape.");
		else if(!weighted) label.append(". Missing until one has a weight above 0.");
		return label;

	}

	/*
	 * A shape some tile fits selects the next such tile after the selected one. Otherwise the selected tile is given the shape.
	 */
	private void click(Terrain terrain , Terrain.TerrainTile selected , int shape) {

		Terrain.TerrainTile first = null , next = null;
		boolean passedSelected = false;
		for(Terrain.TerrainTile tile : terrain.tiles()) {

			if(tile == selected) {

				passedSelected = true;
				continue;

			}

			if(!TerrainCoverage.fits(terrain , tile , shape)) continue;
			if(first == null) first = tile;
			if(passedSelected && next == null) next = tile;

		}

		Terrain.TerrainTile choice = next != null ? next : first;
		if(choice != null) owner.selectTerrainTile(choice.tileId());
		else if(selected != null && !TerrainCoverage.fits(terrain , selected , shape)) owner.giveShape(terrain , selected , shape);

	}

	private void wrap(NkContext context , CharSequence text) {

		nk_layout_row_dynamic(context , 36 , 1);
		nk_text_wrap(context , text);

	}

	/**
	 * Closes this chart. Does nothing after the first call.
	 */
	void finish() {

		if(finished) return;
		finished = true;
		nuklear.removeUserInterface(ui);
		//deferred because this may run during the UI's own layout
		Engine.THE_TEMPORAL.onTrue(() -> true , () -> {

			ui.shutDown();
			region.free();
			bounds.free();
			cell.free();
			own.free();
			ownDim.free();
			other.free();
			background.free();
			middle.free();
			coveredBorder.free();
			missingBorder.free();
			selectedBorder.free();

		});

		onFinish();

	}

}
