package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.NK_DYNAMIC;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_BORDER;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_TITLE;
import static org.lwjgl.nuklear.Nuklear.nk_button_label;
import static org.lwjgl.nuklear.Nuklear.nk_check_label;
import static org.lwjgl.nuklear.Nuklear.nk_fill_rect;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin;
import static org.lwjgl.nuklear.Nuklear.nk_group_end;
import static org.lwjgl.nuklear.Nuklear.nk_image;
import static org.lwjgl.nuklear.Nuklear.nk_image_color;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_label;
import static org.lwjgl.nuklear.Nuklear.nk_label_colored_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_push;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_rgba;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_label;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_style_pop_color;
import static org.lwjgl.nuklear.Nuklear.nk_style_push_color;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_tooltip;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_mouse_clicked;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static org.lwjgl.nuklear.Nuklear.nk_widget_disable_begin;
import static org.lwjgl.nuklear.Nuklear.nk_widget_disable_end;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memFree;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_MOVABLE;
import static sc.core.ui.SCUIConstants.UI_TITLED;
import static sc.core.ui.SCUIConstants.UI_UNSCROLLABLE;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkCommandBuffer;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkRect;

import cs.csss.editor.Editor;
import cs.csss.editor.event.TileSetChangeEvent;
import cs.csss.engine.Engine;
import cs.csss.project.CSSSProject;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;
import net.ss.tiles.Direction;
import net.ss.tiles.Terrain;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The terrain editor of an authored tile set (CTST spec §3.7). On the left are the set's terrains; in the middle, the selected terrain's
 * settings and thumbnails of the set's tiles of its size, which join or leave it; on the right, the selected terrain tile: its weight, Avoid Repeats, and
 * a 3 × 3 grid of what it expects around it, each neighbor cycling through this terrain, empty, the set's other terrains of the same size,
 * then any. Any comes last and is drawn muted, because it also matches this terrain: a tile with an any the matcher counts can be picked
 * inside filled areas, so such tiles are marked and warned about. A corner can only be set while both edges beside it are this terrain, which is the corner rule. Under the selected tile's
 * neighbors is its artboard's name. Coverage... opens a {@link TerrainCoverageMenu}, the chart of the shapes the terrain has tiles for.
 *
 * <p>
 * 	Every change is an undoable {@link TileSetChangeEvent} that replaces the set's terrains.
 * </p>
 */
public class TerrainEditorMenu extends Dialogue {

	//package-private so the coverage chart can open beside this
	static final int WIDTH = 860;
	private static final int HEIGHT = 680 , ROW = 24;

	//the size Editor's terrain thumbnails are drawn at, shown unscaled so they stay crisp
	private static final int THUMBNAIL = 64;

	//colors a new terrain cycles through, RGBA
	private static final int[] COLORS = {0x4CAF50FF , 0x2196F3FF , 0xFF9800FF , 0x9C27B0FF , 0xF44336FF , 0x795548FF , 0x00BCD4FF , 0xCDDC39FF};
	private static final String[] COLOR_NAMES = {"Green" , "Blue" , "Orange" , "Purple" , "Red" , "Brown" , "Cyan" , "Lime"};

	//the 3 x 3 grid, row by row, as Direction ordinals, -1 for the middle
	private static final int[] GRID = {7 , 0 , 1 , 6 , -1 , 2 , 5 , 4 , 3};

	private final Editor editor;
	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final CSSSProject project;
	private final TileSet set;
	private final SCTextEditor name;
	private int selectedTerrain = -1 , selectedTile = 0;
	private volatile boolean finished = false;
	//the open coverage chart, or null
	private TerrainCoverageMenu coverage = null;

	private ByteBuffer checkState = memCalloc(1);
	private NkRect region = NkRect.calloc() , bounds = NkRect.calloc() , cell = NkRect.calloc();
	private NkImage image = NkImage.calloc();
	//a member's border is the terrain's color, set when drawn; tiles in another terrain are tinted
	private NkColor memberColor = NkColor.calloc() , selectionColor = NkColor.calloc() , elsewhereTint = NkColor.calloc();
	//any is drawn muted; a tile with a counted any is marked and warned about in this color
	private NkColor anyText = NkColor.calloc() , warningColor = NkColor.calloc();
	//views of the context's button text colors, looked up once; Nuklear owns them
	private NkColor buttonText = null , buttonTextHover = null;
	private final StringBuilder label = new StringBuilder(160);

	/**
	 * Opens the terrain editor.
	 *
	 * @param editor the editor, which takes the changes
	 * @param nuklear the Nuklear factory
	 * @param project the project
	 * @param set a tile set of the project
	 */
	public TerrainEditorMenu(Editor editor , SCNuklear nuklear , CSSSProject project , TileSet set) {

		this.editor = editor;
		this.nuklear = nuklear;
		this.project = project;
		this.set = set;

		ui = new SCUserInterface(nuklear , "Terrains of " + set.name() , (nuklear.windowWidth() - WIDTH) / 2 , (nuklear.windowHeight() - HEIGHT) / 2 , WIDTH , HEIGHT);
		ui.flags = UI_TITLED|UI_BORDERED|UI_MOVABLE|UI_UNSCROLLABLE;

		SCDynamicRow top = ui.new SCDynamicRow(28);
		top.new SCButton("New Terrain" , this::newTerrain);
		name = top.new SCTextEditor(64);
		top.new SCButton("Rename" , this::rename);
		top.new SCButton("Delete" , this::delete);
		top.new SCButton("Close" , this::finish);

		ui.attachedLayout(this::layout);

		nk_rgba(0xff , 0xff , 0xff , 0xff , selectionColor);
		nk_rgba(0x60 , 0x60 , 0x60 , 0xff , elsewhereTint);
		nk_rgba(0x80 , 0x80 , 0x80 , 0xff , anyText);
		nk_rgba(0xff , 0x98 , 0x00 , 0xff , warningColor);

	}

	// ---- changes ----

	private Terrain selected() {

		List<Terrain> terrains = set.terrains();
		return selectedTerrain >= 0 && selectedTerrain < terrains.size() ? terrains.get(selectedTerrain) : null;

	}

	private void replace(Terrain before , Terrain after) {

		List<Terrain> terrains = new ArrayList<>(set.terrains());
		int index = terrains.indexOf(before);
		if(index < 0) return;
		if(after == null) terrains.remove(index);
		else terrains.set(index , after);
		editor.eventPush(new TileSetChangeEvent(set , set.groups() , terrains));

	}

	private void newTerrain() {

		EnvironmentTile tile = set.selectedTile();
		int width = tile != null ? tile.width() : set.cellWidth() , height = tile != null ? tile.height() : set.cellHeight();
		if(width == 0) return;

		int id = 1;
		for(Terrain x : set.terrains()) id = Math.max(id , x.id() + 1);
		int count = set.terrains().size();
		String typed = name.toString().strip();
		Terrain terrain = new Terrain(id , typed.isEmpty() ? "Terrain " + id : typed , COLORS[count % COLORS.length] , width , height , List.of());
		List<Terrain> terrains = new ArrayList<>(set.terrains());
		terrains.add(terrain);
		editor.eventPush(new TileSetChangeEvent(set , set.groups() , terrains));
		//terrains are kept in ID order, and this one has the largest
		selectedTerrain = terrains.size() - 1;
		selectedTile = 0;

	}

	private void rename() {

		Terrain terrain = selected();
		String typed = name.toString().strip();
		if(terrain == null || typed.isEmpty() || typed.equals(terrain.name())) return;
		replace(terrain , new Terrain(terrain.id() , typed , terrain.color() , terrain.tileWidth() , terrain.tileHeight() , terrain.tiles()));

	}

	private void delete() {

		Terrain terrain = selected();
		if(terrain == null) return;

		//other terrains' tiles stop expecting this one
		List<Terrain> terrains = new ArrayList<>();
		for(Terrain x : set.terrains()) if(x != terrain) {

			List<Terrain.TerrainTile> tiles = new ArrayList<>();
			for(Terrain.TerrainTile tile : x.tiles()) {

				int[] neighbors = neighbors(tile);
				for(int d = 0 ; d < 8 ; d++) if(neighbors[d] == terrain.id()) neighbors[d] = Terrain.ANY;
				tiles.add(new Terrain.TerrainTile(tile.tileId() , tile.weight() , tile.flags() , cornerRule(neighbors , x.id())));

			}

			terrains.add(with(x , tiles));

		}

		editor.eventPush(new TileSetChangeEvent(set , set.groups() , terrains));
		selectedTerrain = -1;

	}

	private static Terrain with(Terrain terrain , List<Terrain.TerrainTile> tiles) {

		List<Terrain.TerrainTile> sorted = new ArrayList<>(tiles);
		sorted.sort((a , b) -> Integer.compare(a.tileId() , b.tileId()));
		return new Terrain(terrain.id() , terrain.name() , terrain.color() , terrain.tileWidth() , terrain.tileHeight() , sorted);

	}

	private static int[] neighbors(Terrain.TerrainTile tile) {

		int[] neighbors = new int[8];
		for(int d = 0 ; d < 8 ; d++) neighbors[d] = tile.neighbor(d);
		return neighbors;

	}

	//a corner may expect something only while both edges beside it are the terrain's own
	private static int[] cornerRule(int[] neighbors , int own) {

		for(int d = 1 ; d < 8 ; d += 2) {

			Direction corner = Direction.of(d);
			if(neighbors[corner.edgeBefore().ordinal()] != own || neighbors[corner.edgeAfter().ordinal()] != own) neighbors[d] = Terrain.ANY;

		}

		return neighbors;

	}

	private Terrain.TerrainTile terrainTile(Terrain terrain , int tileId) {

		for(Terrain.TerrainTile x : terrain.tiles()) if(x.tileId() == tileId) return x;
		return null;

	}

	private Terrain other(int tileId , Terrain except) {

		for(Terrain x : set.terrains()) if(x != except && terrainTile(x , tileId) != null) return x;
		return null;

	}

	private void toggleMember(Terrain terrain , int tileId) {

		List<Terrain.TerrainTile> tiles = new ArrayList<>(terrain.tiles());
		Terrain.TerrainTile existing = terrainTile(terrain , tileId);
		if(existing != null) tiles.remove(existing);
		//a tile belongs to one terrain at most (CTST spec §3.7)
		else if(other(tileId , terrain) == null) {

			int own = terrain.id();
			tiles.add(new Terrain.TerrainTile(tileId , 1 , 0 , own , own , own , own , own , own , own , own));

		} else return;

		replace(terrain , with(terrain , tiles));
		selectedTile = tileId;

	}

	private void changeTile(Terrain terrain , Terrain.TerrainTile tile , int weight , int flags , int[] neighbors) {

		List<Terrain.TerrainTile> tiles = new ArrayList<>(terrain.tiles());
		tiles.set(tiles.indexOf(tile) , new Terrain.TerrainTile(tile.tileId() , weight , flags , cornerRule(neighbors , terrain.id())));
		replace(terrain , with(terrain , tiles));

	}

	/*
	 * The values a neighbor cycles through: this terrain, empty, the others of the same size, then any. Empty comes right after this terrain
	 * so one click turns a neighbor off; any comes last because it matches this terrain too, which is rarely what's meant.
	 */
	private int nextValue(Terrain terrain , int value) {

		List<Integer> values = new ArrayList<>();
		values.add(terrain.id());
		values.add(Terrain.EMPTY);
		for(Terrain x : set.terrains()) if(x != terrain && x.tileWidth() == terrain.tileWidth() && x.tileHeight() == terrain.tileHeight()) values.add(x.id());
		values.add(Terrain.ANY);
		int index = values.indexOf(value);
		return values.get((index + 1) % values.size());

	}

	/*
	 * Counts the neighbors the matcher compares that are any (CTST spec §3.7.3): every edge, and each corner whose edges are both this
	 * terrain. Any matches this terrain too, so such a tile also fits cells where that neighbor is filled.
	 */
	private static int looseNeighbors(Terrain.TerrainTile tile , int own) {

		int count = 0;
		for(int d = 0 ; d < 8 ; d++) {

			if(tile.neighbor(d) != Terrain.ANY) continue;
			Direction direction = Direction.of(d);
			if(!direction.isCorner() || tile.neighbor(direction.edgeBefore().ordinal()) == own && tile.neighbor(direction.edgeAfter().ordinal()) == own) count++;

		}

		return count;

	}

	private String valueName(int value) {

		if(value == Terrain.ANY) return "any";
		if(value == Terrain.EMPTY) return "empty";
		Terrain terrain = set.terrain(value);
		return terrain == null ? "#" + value : terrain.name();

	}

	// ---- layout ----

	private void layout(NkContext context) {

		if(finished) return;
		if(project != null && !project.getTileSets().contains(set)) {

			editor.showTerrainThumbnails(null);
			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "This tile set was deleted.");
			return;

		}

		editor.showTerrainThumbnails(set);
		nk_window_get_content_region(context , region);
		nk_layout_row_begin(context , NK_DYNAMIC , Math.max(100 , region.h() - 52) , 3);

		nk_layout_row_push(context , .22f);
		if(nk_group_begin(context , "Terrains" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			layoutTerrains(context);
			nk_group_end(context);

		}

		Terrain terrain = selected();

		nk_layout_row_push(context , .38f);
		if(nk_group_begin(context , "Terrain" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			if(terrain != null) layoutTerrain(context , terrain);
			nk_group_end(context);

		}

		nk_layout_row_push(context , .40f);
		if(nk_group_begin(context , "Terrain Tile" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			if(terrain != null) layoutTile(context , terrain);
			nk_group_end(context);

		}

		nk_layout_row_end(context);

	}

	private void layoutTerrains(NkContext context) {

		List<Terrain> terrains = set.terrains();
		if(terrains.isEmpty()) {

			nk_layout_row_dynamic(context , 60 , 1);
			nk_text_wrap(context , "No terrains. Select a tile of the size you want, then New Terrain.");

		}

		for(int i = 0 ; i < terrains.size() ; i++) {

			nk_layout_row_dynamic(context , ROW , 1);
			if(selectable(context , terrains.get(i).name() , i == selectedTerrain) && i != selectedTerrain) {

				selectedTerrain = i;
				selectedTile = 0;
				name.setStringBuffer(terrains.get(i).name());

			}

		}

	}

	private void layoutTerrain(NkContext context , Terrain terrain) {

		label.setLength(0);
		label.append("ID ").append(terrain.id()).append(" , tiles ").append(terrain.tileWidth()).append(" x ").append(terrain.tileHeight());
		text(context , label);

		int colorIndex = 0;
		for(int i = 0 ; i < COLORS.length ; i++) if(COLORS[i] == terrain.color()) colorIndex = i;
		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_button_label(context , "Color: " + COLOR_NAMES[colorIndex])) {

			int color = COLORS[(colorIndex + 1) % COLORS.length];
			replace(terrain , new Terrain(terrain.id() , terrain.name() , color , terrain.tileWidth() , terrain.tileHeight() , terrain.tiles()));

		}

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_button_label(context , "Coverage...")) {

			//a second press closes the chart
			if(coverage != null && !coverage.isFinished()) coverage.finish();
			else coverage = new TerrainCoverageMenu(this , nuklear , set);

		}

		nk_layout_row_dynamic(context , 36 , 1);
		nk_text_wrap(context , "Tiles of this size. Click one to add it, and the selected one again to remove it.");

		int color = terrain.color();
		nk_rgba(color >>> 24 , color >>> 16 & 0xff , color >>> 8 & 0xff , 0xff , memberColor);

		nk_window_get_content_region(context , region);
		float spacing = context.style().window().spacing().x();
		int perRow = Math.max(1 , (int) ((region.w() + spacing) / (THUMBNAIL + spacing)));
		NkCommandBuffer canvas = nk_window_get_canvas(context);

		int shown = 0;
		for(int i = 0 ; i < set.numberTiles() ; i++) {

			EnvironmentTile tile = set.tile(i);
			if(tile.width() != terrain.tileWidth() || tile.height() != terrain.tileHeight()) continue;
			Terrain.TerrainTile terrainTile = terrainTile(terrain , tile.id());
			boolean member = terrainTile != null;
			boolean loose = member && looseNeighbors(terrainTile , terrain.id()) > 0;
			Terrain elsewhere = member ? null : other(tile.id() , terrain);

			if(shown++ % perRow == 0) nk_layout_row_static(context , THUMBNAIL , THUMBNAIL , perRow);
			nk_widget_bounds(context , bounds);

			//both must be asked before the widget is laid out
			boolean clicked = nk_widget_is_mouse_clicked(context , NK_BUTTON_LEFT);
			if(nk_widget_is_hovered(context)) {

				label.setLength(0);
				label.append(tile.name());
				if(loose) label.append(" (in this terrain; an any neighbor also matches ").append(terrain.name()).append(')');
				else if(member) label.append(" (in this terrain)");
				else if(elsewhere != null) label.append(" (in ").append(elsewhere.name()).append(", so it can't be added)");
				else label.append(" (click to add)");
				nk_tooltip(context , label);

			}

			int texture = editor.terrainThumbnail(tile.board());
			if(texture == 0) nk_spacer(context);
			else if(elsewhere != null) nk_image_color(context , nk_image_id(texture , image) , elsewhereTint);
			else nk_image(context , nk_image_id(texture , image));

			if(member) nk_stroke_rect(canvas , bounds , 0 , tile.id() == selectedTile ? 3 : 2 , tile.id() == selectedTile ? selectionColor : memberColor);
			//a corner mark for tiles that can also be picked inside filled areas
			if(loose) {

				cell.set(bounds.x() + bounds.w() - 12 , bounds.y() + 3 , 9 , 9);
				nk_fill_rect(canvas , cell , 0 , warningColor);

			}

			if(clicked) {

				if(member && tile.id() != selectedTile) selectedTile = tile.id();
				else toggleMember(terrain , tile.id());

			}

		}

		if(shown == 0) text(context , "No tiles of this size.");

	}

	private void layoutTile(NkContext context , Terrain terrain) {

		Terrain.TerrainTile tile = terrainTile(terrain , selectedTile);
		if(tile == null) {

			nk_layout_row_dynamic(context , 60 , 1);
			nk_text_wrap(context , "Click a tile with a colored border, in the middle column, to edit it.");
			return;

		}

		nk_layout_row_dynamic(context , ROW , 4);
		nk_label(context , "Weight:" , TEXT_LEFT|TEXT_CENTERED);
		if(nk_button_label(context , "-") && tile.weight() > 0) changeTile(terrain , tile , tile.weight() - 1 , tile.flags() , neighbors(tile));
		label.setLength(0);
		label.append(tile.weight());
		nk_label(context , label , TEXT_CENTERED);
		if(nk_button_label(context , "+") && tile.weight() < 0xFFFF) changeTile(terrain , tile , tile.weight() + 1 , tile.flags() , neighbors(tile));

		if(tile.weight() == 0) text(context , "Weight 0: placed by hand only.");

		nk_layout_row_dynamic(context , ROW , 1);
		boolean avoid = nk_check_label(context , "Avoid Repeats" , tile.avoidRepeats());
		if(avoid != tile.avoidRepeats()) changeTile(terrain , tile , tile.weight() , avoid ? Terrain.AVOID_REPEATS : 0 , neighbors(tile));

		text(context , "Expects around it (click to change):");
		int[] neighbors = neighbors(tile);
		for(int row = 0 ; row < 3 ; row++) {

			nk_layout_row_dynamic(context , 34 , 3);
			for(int column = 0 ; column < 3 ; column++) {

				int d = GRID[row * 3 + column];
				if(d < 0) {

					nk_spacer(context);
					continue;

				}

				boolean corner = (d & 1) == 1;
				Direction direction = Direction.of(d);
				boolean allowed = !corner || neighbors[direction.edgeBefore().ordinal()] == terrain.id() && neighbors[direction.edgeAfter().ordinal()] == terrain.id();
				boolean muted = allowed && neighbors[d] == Terrain.ANY;
				if(!allowed) nk_widget_disable_begin(context);
				if(muted) {

					if(buttonText == null) {

						buttonText = context.style().button().text_normal();
						buttonTextHover = context.style().button().text_hover();

					}

					nk_style_push_color(context , buttonText , anyText);
					nk_style_push_color(context , buttonTextHover , anyText);

				}

				boolean pressed = nk_button_label(context , allowed ? valueName(neighbors[d]) : "-");
				if(muted) {

					nk_style_pop_color(context);
					nk_style_pop_color(context);

				}

				if(!allowed) nk_widget_disable_end(context);

				if(pressed && allowed) {

					int own = terrain.id() , before = neighbors[d];
					neighbors[d] = nextValue(terrain , before);
					//a corner the corner rule ignored, and which this edge now enables, starts as this terrain rather than any
					if(!corner && before != own && neighbors[d] == own) {

						int after = (d + 1) % 8 , beforeCorner = (d + 7) % 8;
						if(neighbors[(d + 2) % 8] == own) neighbors[after] = own;
						if(neighbors[(d + 6) % 8] == own) neighbors[beforeCorner] = own;

					}

					changeTile(terrain , tile , tile.weight() , tile.flags() , neighbors);

				}

			}

		}

		if(looseNeighbors(tile , terrain.id()) > 0) {

			label.setLength(0);
			label.append("A neighbor set to any also matches ").append(terrain.name()).append(", so this tile can be picked inside filled ")
				.append(terrain.name()).append(". Click it to choose empty or a terrain.");
			nk_layout_row_dynamic(context , 54 , 1);
			nk_label_colored_wrap(context , label , warningColor);

		}

		//which artboard is being edited, under its neighbors
		EnvironmentTile authored = set.tileById(tile.tileId());
		label.setLength(0);
		if(authored == null) label.append("Tile ").append(tile.tileId());
		else label.append("Artboard: ").append(authored.name());
		text(context , label);

	}

	private boolean selectable(NkContext context , CharSequence text , boolean selected) {

		checkState.put(0 , (byte)(selected ? 1 : 0));
		return nk_selectable_label(context , text , TEXT_LEFT|TEXT_CENTERED , checkState);

	}

	private void text(NkContext context , CharSequence text) {

		nk_layout_row_dynamic(context , 20 , 1);
		nk_label(context , text , TEXT_LEFT|TEXT_CENTERED);

	}

	// ---- for the coverage chart ----

	/**
	 * Returns whether this editor has closed.
	 *
	 * @return Whether this editor has closed.
	 */
	boolean isFinished() {

		return finished;

	}

	/**
	 * Returns the selected terrain, for the coverage chart.
	 *
	 * @return The selected terrain, or {@code null} if there is none or the set was deleted.
	 */
	Terrain coverageTerrain() {

		if(project != null && !project.getTileSets().contains(set)) return null;
		return selected();

	}

	/**
	 * Returns the selected tile of {@code terrain}.
	 *
	 * @param terrain the selected terrain
	 * @return The selected terrain tile, or {@code null}.
	 */
	Terrain.TerrainTile selectedTerrainTile(Terrain terrain) {

		return terrainTile(terrain , selectedTile);

	}

	/**
	 * Selects a tile of the selected terrain.
	 *
	 * @param tileId ID of the tile
	 */
	void selectTerrainTile(int tileId) {

		selectedTile = tileId;

	}

	/**
	 * Gives a terrain tile a shape, as one undoable change: the shape's own neighbors expect this terrain, its other counted neighbors expect
	 * empty, and corners the corner rule ignores expect any.
	 *
	 * @param terrain the terrain
	 * @param tile a tile of it
	 * @param shape a normalized shape mask (CTST spec §3.7.2)
	 */
	void giveShape(Terrain terrain , Terrain.TerrainTile tile , int shape) {

		int[] neighbors = new int[8];
		for(int d = 0 ; d < 8 ; d++) neighbors[d] = (shape >> d & 1) == 1 ? terrain.id() : Terrain.EMPTY;
		//cornerRule sets the corners beside a non-terrain edge back to any
		changeTile(terrain , tile , tile.weight() , tile.flags() , neighbors);

	}

	private void finish() {

		if(finished) return;
		finished = true;
		if(coverage != null) coverage.finish();
		nuklear.removeUserInterface(ui);
		editor.showTerrainThumbnails(null);
		Engine.THE_TEMPORAL.onTrue(() -> true , () -> {

			ui.shutDown();
			memFree(checkState);
			region.free();
			bounds.free();
			image.free();
			memberColor.free();
			selectionColor.free();
			elsewhereTint.free();
			anyText.free();
			buttonText = null;
			buttonTextHover = null;
			warningColor.free();
			cell.free();

		});

		onFinish();

	}

}
