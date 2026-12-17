package cs.csss.editor;

import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.NK_DYNAMIC;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_BORDER;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_TITLE;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin;
import static org.lwjgl.nuklear.Nuklear.nk_group_end;
import static org.lwjgl.nuklear.Nuklear.nk_image;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_label_colored_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_push;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_rgba;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_tooltip;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_mouse_clicked;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memFree;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_TITLED;
import static sc.core.ui.SCUIConstants.UI_UNSCROLLABLE;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkRect;

import cs.csss.editor.event.AddTileEvent;
import cs.csss.editor.event.DeleteTileSetEvent;
import cs.csss.editor.event.RemoveTileEvent;
import cs.csss.editor.event.TileSetChangeEvent;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;
import cs.csss.ui.menus.Dialogue;
import net.ss.tiles.TileGroup;
import sc.core.SCShutDown;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The Tile Set Editor panel, for authoring tile sets from artboards. From left to right it holds the project's tile sets, which choose the
 * current one; the current set's settings, its picker groups and the selected tile; then thumbnails of its tiles, which choose the selected
 * tile. Terrains are edited in the terrain editor and sets are written as {@code .ctst} files by Export, both opened from here.
 *
 * <p>
 * 	Artboards join the current set with Add Current Artboard: any brush picks the current artboard as usual. Laying out allocates nothing on
 * 	the heap except for messages and Nuklear's canvas wrapper.
 * </p>
 */
final class TileSetEditorPanel implements SCShutDown {

	private static final int THUMBNAIL_SIZE = 64 , ROW_HEIGHT = 25 , BUTTON_HEIGHT = 30;

	private static final float SETS_RATIO = .2f , CONFIGURATOR_RATIO = .3f , TILES_RATIO = .5f;

	private static final int TEXT_OPTIONS = TEXT_LEFT|TEXT_CENTERED;

	/** Shown when the current artboard is already a tile of the set. */
	static final String ALREADY_IN_SET = "The current artboard is already a tile of this set.";

	/** Shown when the current artboard's size breaks the size rule. */
	static final String WRONG_SIZE = "Every tile's width and height must be whole multiples of the smallest tile's. The current artboard doesn't fit.";

	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final Editor editor;
	private final ArtboardTileThumbnails thumbnails;

	private boolean show = false;
	private volatile String refusal = null;
	private int selectedGroup = -1;

	//made once so laying out makes no garbage; freed in shutDown
	private ByteBuffer selectableState = memCalloc(1);
	private NkRect region = NkRect.calloc() , bounds = NkRect.calloc();
	private NkImage image = NkImage.calloc();
	private NkColor selectionColor = NkColor.calloc() , refusalColor = NkColor.calloc();
	private final StringBuilder label = new StringBuilder(128);

	/**
	 * Creates the panel, hidden.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param thumbnails the tile thumbnails
	 * @param leftX supplier of the panel's left edge, read every frame
	 * @param topY supplier of the panel's top edge, read every frame
	 * @param width supplier of the panel's width, read every frame
	 * @param height supplier of the panel's height, read every frame
	 */
	TileSetEditorPanel(
		Editor editor ,
		SCNuklear nuklear ,
		ArtboardTileThumbnails thumbnails ,
		IntSupplier leftX ,
		IntSupplier topY ,
		IntSupplier width ,
		IntSupplier height
	) {

		this.editor = editor;
		this.nuklear = nuklear;
		this.thumbnails = thumbnails;

		nk_rgba(0xe0 , 0xe0 , 0xe0 , 0xff , selectionColor);
		nk_rgba(0xff , 0x50 , 0x50 , 0xff , refusalColor);

		ui = new SCUserInterface(nuklear , "Tile Set Editor" , 0.203f , 0.42f , 0.594f , 0.552f) {

			//see AnimationPanel: a panel under a dialogue mustn't come to the front on the frame a dialogue's text field is clicked
			@Override public boolean hovered() {

				return super.hovered() && Dialogue.numberOpenDialogues() == 0;

			}

		};

		nuklear.removeUserInterface(ui);

		ui.flags = UI_TITLED|UI_BORDERED|UI_UNSCROLLABLE;
		ui.positioner.leftXSetter(leftX).topYSetter(topY).widthSetter(width).heightSetter(height);
		ui.attachedLayout(this::layout);

	}

	/**
	 * Shows or hides the panel.
	 */
	void toggleShow() {

		show = !show;
		refusal = null;

		if(!show) nuklear.removeUserInterface(ui);
		else {

			nuklear.addUserInterface(ui);
			//a UI that isn't in the list of UIs isn't resized with the window
			ui.computePositionsAndDimensions();

		}

	}

	/** @return whether the panel is showing */
	boolean showing() {

		return show;

	}

	/** @return the top of the panel on the screen */
	int topY() {

		return ui.positioner.topY();

	}

	/** @return the panel's user interface, which the panel slot resizes */
	SCUserInterface ui() {

		return ui;

	}

	private void layout(NkContext context) {

		CSSSProject project = editor.project();
		nk_window_get_content_region(context , region);

		//the window's title and padding are already left out of the region, this leaves room for the row's own spacing
		nk_layout_row_begin(context , NK_DYNAMIC , region.h() - 8 , 3);

		nk_layout_row_push(context , SETS_RATIO);
		if(nk_group_begin(context , "Tile Sets" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			if(project != null) layoutSets(context , project);
			nk_group_end(context);

		}

		TileSet current = project == null ? null : project.currentTileSet();

		nk_layout_row_push(context , CONFIGURATOR_RATIO);
		if(nk_group_begin(context , "Current Tile Set" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			layoutConfigurator(context , project , current);
			nk_group_end(context);

		}

		nk_layout_row_push(context , TILES_RATIO);
		if(nk_group_begin(context , "Tiles" , NK_WINDOW_BORDER|NK_WINDOW_TITLE)) {

			layoutTiles(context , current);
			nk_group_end(context);

		}

		nk_layout_row_end(context);

	}

	private void layoutSets(NkContext context , CSSSProject project) {

		nk_layout_row_dynamic(context , BUTTON_HEIGHT , 1);
		if(nk_button_text(context , "New Tile Set")) editor.startNewTileSet();

		TileSet current = project.currentTileSet();
		List<TileSet> sets = project.getTileSets();
		for(int i = 0 , number = sets.size() ; i < number ; i++) {

			TileSet set = sets.get(i);
			selectableState.put(0 , (byte) (set == current ? 1 : 0));

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			//clicking the current one leaves it current rather than deselecting it
			if(nk_selectable_text(context , set.name() , TEXT_OPTIONS , selectableState) && set != current) {

				project.currentTileSet(set);
				refusal = null;
				selectedGroup = -1;
				thumbnails.markStale();

			}

		}

	}

	private void layoutConfigurator(NkContext context , CSSSProject project , TileSet set) {

		if(set == null) {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "Create a tile set, or choose one from the list.");
			return;

		}

		text(context , set.name());

		label.setLength(0);
		label.append("Tiles: ").append(set.numberTiles()).append("   Terrains: ").append(set.terrains().size());
		text(context , label);

		label.setLength(0);
		if(set.cellWidth() == 0) label.append("Cell size: set by the smallest tile");
		else label.append("Cell size: ").append(set.cellWidth()).append(" x ").append(set.cellHeight());
		text(context , label);

		nk_layout_row_dynamic(context , BUTTON_HEIGHT , 2);
		if(nk_button_text(context , "Rename")) editor.startRenameTileSet(set);
		if(nk_button_text(context , "Delete")) {

			editor.eventPush(new DeleteTileSetEvent(project , set));
			thumbnails.markStale();

		}

		nk_layout_row_dynamic(context , BUTTON_HEIGHT , 1);
		if(nk_button_text(context , "Add Current Artboard")) addCurrentArtboard(project , set);

		nk_layout_row_dynamic(context , BUTTON_HEIGHT , 2);
		if(nk_button_text(context , "Terrains...")) editor.startTerrainEditor(set);
		if(nk_button_text(context , "Export...")) editor.startExportTileSet(set);

		EnvironmentTile selected = set.selectedTile();
		if(selected != null) {

			label.setLength(0);
			label.append("Selected: ").append(selected.name()).append(" (ID ").append(selected.id()).append(')');
			text(context , label);

			label.setLength(0);
			label.append(selected.width()).append(" x ").append(selected.height());
			text(context , label);

			nk_layout_row_dynamic(context , BUTTON_HEIGHT , 1);
			if(nk_button_text(context , "Remove From Set")) {

				editor.eventPush(new RemoveTileEvent(set , selected));
				thumbnails.markStale();

			}

		}

		layoutGroups(context , set);

		String refusal = this.refusal;
		if(refusal != null) {

			nk_layout_row_dynamic(context , 60 , 1);
			nk_label_colored_wrap(context , refusal , refusalColor);

		}

	}

	private void layoutGroups(NkContext context , TileSet set) {

		List<TileGroup> groups = set.groups();
		text(context , groups.isEmpty() ? "Groups: none. Break Apart makes them." : "Groups:");
		if(selectedGroup >= groups.size()) selectedGroup = -1;

		for(int i = 0 ; i < groups.size() ; i++) {

			TileGroup group = groups.get(i);
			selectableState.put(0 , (byte) (i == selectedGroup ? 1 : 0));
			label.setLength(0);
			label.append(group.name()).append("  (").append(group.columns()).append(" x ").append(group.rows()).append(')');
			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_selectable_text(context , label , TEXT_OPTIONS , selectableState)) selectedGroup = i == selectedGroup ? -1 : i;

		}

		if(selectedGroup < 0) return;
		nk_layout_row_dynamic(context , BUTTON_HEIGHT , 2);
		TileGroup chosen = groups.get(selectedGroup);
		if(nk_button_text(context , "Rename Group")) editor.startRenameTileGroup(set , chosen);
		if(nk_button_text(context , "Delete Group")) {

			List<TileGroup> kept = new ArrayList<>(groups);
			kept.remove(selectedGroup);
			editor.eventPush(new TileSetChangeEvent(set , kept , set.terrains()));
			selectedGroup = -1;

		}

	}

	private void addCurrentArtboard(CSSSProject project , TileSet set) {

		Artboard current = editor.currentArtboard();
		if(current == null) return;
		Artboard source = project.levelArtboard(current);
		if(set.contains(source)) refusal = ALREADY_IN_SET;
		else if(!set.acceptsSize(source.width() , source.height())) refusal = WRONG_SIZE;
		else {

			refusal = null;
			editor.eventPush(new AddTileEvent(set , source));
			thumbnails.markStale();

		}

	}

	private void layoutTiles(NkContext context , TileSet set) {

		if(set == null) return;

		int number = set.numberTiles();
		if(number == 0) {

			nk_layout_row_dynamic(context , 40 , 1);
			nk_text_wrap(context , "No tiles. Select an artboard, then press Add Current Artboard, or use Break Apart.");
			return;

		}

		nk_window_get_content_region(context , region);
		float spacing = context.style().window().spacing().x();
		int perRow = Math.max(1 , (int) ((region.w() + spacing) / (THUMBNAIL_SIZE + spacing)));
		EnvironmentTile selected = set.selectedTile();

		for(int i = 0 ; i < number ; i++) {

			if(i % perRow == 0) nk_layout_row_static(context , THUMBNAIL_SIZE , THUMBNAIL_SIZE , perRow);

			EnvironmentTile tile = set.tile(i);
			nk_widget_bounds(context , bounds);

			//must be asked before the widget is laid out
			boolean clicked = nk_widget_is_mouse_clicked(context , NK_BUTTON_LEFT);
			if(nk_widget_is_hovered(context)) nk_tooltip(context , tile.name());

			int texture = thumbnails.texture(tile.board());
			if(texture != 0) nk_image(context , nk_image_id(texture , image));
			else nk_spacer(context);

			if(tile == selected) nk_stroke_rect(nk_window_get_canvas(context) , bounds , 0 , 2 , selectionColor);

			if(clicked && tile != selected) {

				set.selectedTile(tile);
				refusal = null;

			}

		}

	}

	private void text(NkContext context , CharSequence text) {

		nk_layout_row_dynamic(context , 20 , 1);
		nk_text(context , text , TEXT_OPTIONS);

	}

	@Override public void shutDown() {

		if(selectableState == null) return;

		//STEEL frees the UIs in its list when it shuts down
		if(!show) toggleShow();

		memFree(selectableState);
		selectableState = null;
		region.free();
		region = null;
		bounds.free();
		bounds = null;
		image.free();
		image = null;
		selectionColor.free();
		selectionColor = null;
		refusalColor.free();
		refusalColor = null;

	}

	@Override public boolean isFreed() {

		return selectableState == null;

	}

}
