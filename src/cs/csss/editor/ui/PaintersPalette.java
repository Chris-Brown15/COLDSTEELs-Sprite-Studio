package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_LEFT;
import static org.lwjgl.nuklear.Nuklear.NK_WINDOW_BORDER;
import static org.lwjgl.nuklear.Nuklear.nk_button_color;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_fill_rect;
import static org.lwjgl.nuklear.Nuklear.nk_group_begin;
import static org.lwjgl.nuklear.Nuklear.nk_group_end;
import static org.lwjgl.nuklear.Nuklear.nk_group_set_scroll;
import static org.lwjgl.nuklear.Nuklear.nk_input_is_mouse_down;
import static org.lwjgl.nuklear.Nuklear.nk_input_is_mouse_hovering_rect;
import static org.lwjgl.nuklear.Nuklear.nk_input_is_mouse_pressed;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_static;
import static org.lwjgl.nuklear.Nuklear.nk_rect;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_spacer;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_rect;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region;
import static cs.csss.ui.utils.UIUtils.toByte;
import static sc.core.ui.SCUIConstants.*;

import java.util.IdentityHashMap;
import java.util.List;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkCommandBuffer;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkInput;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.IndexPixel;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;

/**
 * The painter's palette: the cells of the shown palette, kept in reach while drawing, laid out in the color panel in place of the color
 * picker. The header shows the active cell and the recent cells. Below it, a list of the palette's subregions sits beside the cells of the
 * chosen one.
 *
 * <p>
 * 	Clicking a cell picks it, and brushes then draw with that cell, so the pixels stay tied to it and change when it is recolored. Dragging
 * 	across several cells stamps them: they follow the cursor with the select area brush until a click places them. In the palette editor a
 * 	click picks the cell's color instead.
 * </p>
 * <p>
 * 	Cells are drawn straight onto the window's canvas from the palette's memory, only those in view, with nothing allocated per frame.
 * </p>
 */
public class PaintersPalette {

	/**
	 * Heights of the rows this lays out, in order.
	 */
	static final float HEADER_ROW = 36 , RECENT_ROW = 22 , BODY_ROW = 230;

	/**
	 * Width the color panel takes while this is shown.
	 */
	static final int PANEL_WIDTH = 360;

	private static final int LIST_WIDTH = 112 , MIN_CELL = 8 , MAX_CELL = 32 , CELL_STEP = 4 , DEFAULT_CELL = 16;
	private static final String CELLS_GROUP = "Painter's Cells" , REGIONS_GROUP = "Painter's Regions";

	private final Editor editor;

	//the subregion whose cells are shown, or null for the whole palette, and the cell size of each subregion
	private Subregion region;
	private final IdentityHashMap<Subregion , Integer> cellSizes = new IdentityHashMap<>();
	private int wholePaletteCellSize = DEFAULT_CELL;

	//a press in the cells, its cell and the cell under the cursor, as palette indices
	private boolean pressing = false;
	private int pressX , pressY , dragX , dragY;

	//the active cell seen last frame, to notice it was picked elsewhere and scroll to it
	private LookupPixel lastActive;
	private int pendingScrollX = -1 , pendingScrollY = -1;
	private float cellsViewWidth = 200 , cellsViewHeight = 200;

	//reused every frame
	private final NkColor color = NkColor.calloc() , checkerLight = NkColor.calloc() , checkerDark = NkColor.calloc();
	private final NkColor highlight = NkColor.calloc() , active = NkColor.calloc();
	private final StringBuilder label = new StringBuilder(48);
	//views of the context's text color and input, made once since every accessor call makes a new view
	private NkColor textColor;
	private NkInput input;
	private NkVec2 mouse;

	/**
	 * Creates the painter's palette.
	 *
	 * @param editor the editor
	 */
	public PaintersPalette(Editor editor) {

		this.editor = editor;
		checkerLight.set((byte) 115 , (byte) 115 , (byte) 115 , (byte) 255);
		checkerDark.set((byte) 77 , (byte) 77 , (byte) 77 , (byte) 255);
		highlight.set((byte) 0 , (byte) 255 , (byte) 255 , (byte) 255);
		active.set((byte) 255 , (byte) 255 , (byte) 255 , (byte) 255);

	}

	/**
	 * Lays out the painter's palette, filling the rows given by {@link #HEADER_ROW}, {@link #RECENT_ROW} and {@link #BODY_ROW}.
	 *
	 * @param context the Nuklear context
	 */
	void layout(NkContext context) {

		CSSSProject project = editor.project();
		if(project == null) return;

		PaletteSet set = project.paletteSet();
		ArtboardPalette palette = set.shown().palette();
		List<Subregion> subregions = set.subregions();
		if(region != null && !subregions.contains(region)) region = null;

		Artboard current = project.currentArtboard();
		boolean visual = current == null || current.isActiveLayerVisual();

		if(input == null) {

			//the style and input are part of the context, so these views stay valid
			textColor = context.style().text().color();
			input = context.input();
			mouse = input.mouse().pos();

		}

		try(MemoryStack stack = MemoryStack.stackPush()) {

			noticePickedElsewhere(set);
			header(context , stack , palette , set , visual);
			recentCells(context , stack , palette);

			nk_layout_row_template_begin(context , BODY_ROW);
			nk_layout_row_template_push_static(context , LIST_WIDTH);
			nk_layout_row_template_push_dynamic(context);
			nk_layout_row_template_end(context);

			regionList(context , stack , subregions);
			cells(context , stack , palette);

		}

	}

	private void header(NkContext context , MemoryStack stack , ArtboardPalette palette , PaletteSet set , boolean visual) {

		nk_layout_row_template_begin(context , HEADER_ROW);
		nk_layout_row_template_push_static(context , HEADER_ROW);
		nk_layout_row_template_push_dynamic(context);
		nk_layout_row_template_push_static(context , 26);
		nk_layout_row_template_push_static(context , 26);
		nk_layout_row_template_end(context);

		LookupPixel cell = editor.activeCell();
		NkRect swatch = nk_widget_bounds(context , NkRect.malloc(stack));
		nk_spacer(context);
		NkCommandBuffer canvas = nk_window_get_canvas(context);
		NkRect box = nk_rect(swatch.x() + 2 , swatch.y() + 2 , swatch.w() - 4 , swatch.h() - 4 , NkRect.malloc(stack));
		if(cell != null) drawCell(canvas , box , palette , cell.unsignedLookupX() , cell.unsignedLookupY());
		nk_stroke_rect(canvas , box , 0 , 1 , textColor);

		label.setLength(0);
		if(!visual) label.append("Cells draw in visual layers only");
		else if(cell == null) label.append("Click a cell to draw with it");
		else {

			int x = cell.unsignedLookupX() , y = cell.unsignedLookupY();
			label.append('(').append(x).append(", ").append(y).append(')');
			Subregion in = set.smallestContaining(x , y);
			if(in != null) label.append(" - ").append(in.name());
			if(!editor.usingPaletteCell() && !editor.paletteEditing()) label.append(" (not in use)");

		}

		nk_text(context , label , TEXT_LEFT|TEXT_MIDDLE);

		int size = cellSize();
		if(nk_button_text(context , "-")) cellSize(Math.max(MIN_CELL , size - CELL_STEP));
		if(nk_button_text(context , "+")) cellSize(Math.min(MAX_CELL , size + CELL_STEP));

	}

	private void recentCells(NkContext context , MemoryStack stack , ArtboardPalette palette) {

		int number = editor.numberRecentCells();
		if(number == 0) {

			nk_layout_row_dynamic(context , RECENT_ROW , 1);
			nk_text(context , "Recent cells show here." , TEXT_LEFT|TEXT_MIDDLE);
			return;

		}

		nk_layout_row_static(context , RECENT_ROW , (int) RECENT_ROW , 8);
		for(int i = 0 ; i < number ; i++) {

			int packed = editor.recentCell(i);
			int x = packed % 256 , y = packed / 256;
			setColor(color , palette.displayRGBA(x , y));
			if(nk_button_color(context , color)) editor.selectPaletteCell(x , y);

		}

	}

	private void regionList(NkContext context , MemoryStack stack , List<Subregion> subregions) {

		if(!nk_group_begin(context , REGIONS_GROUP , NK_WINDOW_BORDER)) return;

		nk_layout_row_dynamic(context , 20 , 1);
		if(nk_selectable_text(context , "Whole Palette" , TEXT_LEFT|TEXT_MIDDLE , toByte(stack , region == null)) && region != null) {

			region = null;
			pendingScrollX = pendingScrollY = 0;

		}

		for(Subregion x : subregions) {

			if(nk_widget_is_hovered(context)) editor.hoveredSubregion(x);
			if(nk_selectable_text(context , x.name() , TEXT_LEFT|TEXT_MIDDLE , toByte(stack , region == x)) && region != x) {

				region = x;
				pendingScrollX = pendingScrollY = 0;

			}

		}

		nk_group_end(context);

	}

	private void cells(NkContext context , MemoryStack stack , ArtboardPalette palette) {

		if(pendingScrollX >= 0) {

			nk_group_set_scroll(context , CELLS_GROUP , pendingScrollX , pendingScrollY);
			pendingScrollX = pendingScrollY = -1;

		}

		if(!nk_group_begin(context , CELLS_GROUP , NK_WINDOW_BORDER)) return;

		int left = region != null ? region.leftX() : 0 , bottom = region != null ? region.bottomY() : 0;
		int columns = region != null ? region.width() : palette.width() , rows = region != null ? region.height() : palette.height();
		int size = cellSize();

		NkRect view = nk_window_get_content_region(context , NkRect.malloc(stack));
		cellsViewWidth = view.w();
		cellsViewHeight = view.h();

		//one widget as large as all the cells, so the group scrolls over them
		nk_layout_row_static(context , rows * size , columns * size , 1);
		NkRect bounds = nk_widget_bounds(context , NkRect.malloc(stack));
		nk_spacer(context);

		NkCommandBuffer canvas = nk_window_get_canvas(context);
		NkRect box = NkRect.malloc(stack);

		//only the cells in view are drawn; rows count down from the top, where the highest palette row is
		int firstColumn = Math.max(0 , (int) ((view.x() - bounds.x()) / size));
		int lastColumn = Math.min(columns - 1 , (int) ((view.x() + view.w() - bounds.x()) / size));
		int firstRow = Math.max(0 , (int) ((view.y() - bounds.y()) / size));
		int lastRow = Math.min(rows - 1 , (int) ((view.y() + view.h() - bounds.y()) / size));
		for(int row = firstRow ; row <= lastRow ; row++) for(int column = firstColumn ; column <= lastColumn ; column++) {

			nk_rect(bounds.x() + column * size , bounds.y() + row * size , size , size , box);
			drawCell(canvas , box , palette , left + column , bottom + rows - 1 - row);

		}

		boolean inView = nk_input_is_mouse_hovering_rect(input , view);
		int mouseColumn = (int) Math.floor((mouse.x() - bounds.x()) / size) , mouseRow = (int) Math.floor((mouse.y() - bounds.y()) / size);
		boolean onCell = inView && mouseColumn >= 0 && mouseColumn < columns && mouseRow >= 0 && mouseRow < rows;
		int hoverX = left + mouseColumn , hoverY = bottom + rows - 1 - mouseRow;

		//outlines the active cell, and the hovered one or the cells being dragged over
		LookupPixel cell = editor.activeCell();
		if(cell != null) outline(canvas , box , bounds , size , left , bottom , rows , cell.unsignedLookupX() , cell.unsignedLookupY() , 1 , 1 , active);

		if(pressing) {

			if(onCell) {

				dragX = hoverX;
				dragY = hoverY;

			}

			int boxLeft = Math.min(pressX , dragX) , boxBottom = Math.min(pressY , dragY);
			outline(canvas , box , bounds , size , left , bottom , rows , boxLeft , boxBottom , Math.abs(dragX - pressX) + 1 , Math.abs(dragY - pressY) + 1 , highlight);

			if(!nk_input_is_mouse_down(input , NK_BUTTON_LEFT)) {

				pressing = false;
				if(pressX == dragX && pressY == dragY) {

					editor.selectPaletteCell(pressX , pressY);
					//picked where it can be seen, so the view doesn't move to it
					lastActive = editor.activeCell();

				} else stamp(palette , boxLeft , boxBottom , Math.abs(dragX - pressX) + 1 , Math.abs(dragY - pressY) + 1);

			}

		} else if(onCell) {

			outline(canvas , box , bounds , size , left , bottom , rows , hoverX , hoverY , 1 , 1 , highlight);
			if(nk_input_is_mouse_pressed(input , NK_BUTTON_LEFT)) {

				pressing = true;
				pressX = dragX = hoverX;
				pressY = dragY = hoverY;

			}

		}

		nk_group_end(context);

	}

	/*
	 * Fills a cell's box with its color, over a checker if it is translucent. Free cells draw nothing, so the panel's background shows.
	 */
	private void drawCell(NkCommandBuffer canvas , NkRect box , ArtboardPalette palette , int x , int y) {

		if(!palette.isOccupied(x , y)) return;

		float boxX = box.x() , boxY = box.y() , width = box.w() , height = box.h();

		int rgba = palette.displayRGBA(x , y);
		if((rgba & 0xff) != 0xff) {

			float halfWidth = width / 2 , halfHeight = height / 2;
			nk_fill_rect(canvas , box.set(boxX , boxY , halfWidth , halfHeight) , 0 , checkerLight);
			nk_fill_rect(canvas , box.set(boxX + halfWidth , boxY + halfHeight , halfWidth , halfHeight) , 0 , checkerLight);
			nk_fill_rect(canvas , box.set(boxX + halfWidth , boxY , halfWidth , halfHeight) , 0 , checkerDark);
			nk_fill_rect(canvas , box.set(boxX , boxY + halfHeight , halfWidth , halfHeight) , 0 , checkerDark);
			box.set(boxX , boxY , width , height);

		}

		setColor(color , rgba);
		nk_fill_rect(canvas , box , 0 , color);

	}

	//strokes the box of the cells from (x , y) to (x + width , y + height), right and top exclusive
	private static void outline(
		NkCommandBuffer canvas ,
		NkRect box ,
		NkRect bounds ,
		int size ,
		int left ,
		int bottom ,
		int rows ,
		int x ,
		int y ,
		int width ,
		int height ,
		NkColor color
	) {

		int column = x - left , rowFromTop = bottom + rows - (y + height);
		nk_rect(bounds.x() + column * size , bounds.y() + rowFromTop * size , width * size , height * size , box);
		nk_stroke_rect(canvas , box , 0 , 2 , color);

	}

	/*
	 * Floats the cells of the given box of the palette, skipping free and fully transparent ones, so a click places them.
	 */
	private void stamp(ArtboardPalette palette , int left , int bottom , int width , int height) {

		IndexPixel[][] cells = new IndexPixel[height][width];
		ColorPixel[][] colors = new ColorPixel[height][width];
		boolean any = false;
		for(int row = 0 ; row < height ; row++) for(int column = 0 ; column < width ; column++) {

			int x = left + column , y = bottom + row;
			if(!palette.isOccupied(x , y) || (palette.displayRGBA(x , y) & 0xff) == 0) continue;
			cells[row][column] = new IndexPixel(x , y);
			colors[row][column] = palette.get(x , y);
			any = true;

		}

		if(any) editor.stampPaletteCells(cells , colors);

	}

	/*
	 * If the active cell was picked somewhere else, such as by the eye dropper, shows the smallest subregion containing it and scrolls to
	 * it.
	 */
	private void noticePickedElsewhere(PaletteSet set) {

		LookupPixel cell = editor.activeCell();
		if(cell == lastActive) return;
		lastActive = cell;
		if(cell == null || pressing) return;

		int x = cell.unsignedLookupX() , y = cell.unsignedLookupY();
		if(region == null || !region.contains(x , y)) region = set.smallestContaining(x , y);

		int left = region != null ? region.leftX() : 0 , bottom = region != null ? region.bottomY() : 0;
		int rows = region != null ? region.height() : ArtboardPalette.MAX_HEIGHT;
		int size = cellSize();
		pendingScrollX = (int) Math.max(0 , (x - left) * size - cellsViewWidth / 2);
		pendingScrollY = (int) Math.max(0 , (bottom + rows - 1 - y) * size - cellsViewHeight / 2);

	}

	private int cellSize() {

		return region == null ? wholePaletteCellSize : cellSizes.getOrDefault(region , DEFAULT_CELL);

	}

	private void cellSize(int size) {

		if(region == null) wholePaletteCellSize = size;
		else cellSizes.put(region , size);

	}

	private static void setColor(NkColor color , int rgba) {

		color.set((byte) (rgba >>> 24) , (byte) (rgba >>> 16) , (byte) (rgba >>> 8) , (byte) rgba);

	}

	/**
	 * Frees the colors reused when drawing cells.
	 */
	public void shutDown() {

		color.free();
		checkerLight.free();
		checkerDark.free();
		highlight.free();
		active.free();

	}
}
