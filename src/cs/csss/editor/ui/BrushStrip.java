package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.NK_BUTTON_RIGHT;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_input_is_mouse_down;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_rect;
import static org.lwjgl.nuklear.Nuklear.nk_style_pop_color;
import static org.lwjgl.nuklear.Nuklear.nk_style_pop_style_item;
import static org.lwjgl.nuklear.Nuklear.nk_style_push_color;
import static org.lwjgl.nuklear.Nuklear.nk_style_push_style_item;
import static org.lwjgl.nuklear.Nuklear.nk_tooltip;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nnk_draw_image;
import static org.lwjgl.nuklear.Nuklear.nnk_window_get_canvas;
import static sc.core.ui.SCUIConstants.*;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkInput;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkStyleButton;
import org.lwjgl.nuklear.NkStyleWindow;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.ScriptType;
import cs.csss.editor.brush.CSSSBrush;
import cs.csss.engine.UITheme;
import cs.csss.ui.utils.UIUtils;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The brushes as a column of icon buttons hugging the left edge of the window, below the color panel. Clicking an icon picks its brush, and
 * double clicking it opens the brush's {@link BrushOptionsMenu} beside it. If the window is too short for one column, the strip uses as
 * many as it needs.
 */
public class BrushStrip {

	//buttons are icons of the theme's set with a margin around them
	private static final int BUTTON_SIZE = BrushIcons.SIZE + 8;

	//entries after the built in brushes
	private static final int SCRIPT = 12 , ENTRIES = 13;

	private final Editor editor;
	private final SCUserInterface ui;
	private final BrushIcons icons;
	private final LHSPanel lhs;
	private final BrushOptionsMenu options;

	//the built in brushes in the order they were made; the script brushes are read from the editor since choosing a script replaces them
	private final CSSSBrush[] brushes;
	private final BrushIcons.Icon[] entryIcons = {
		BrushIcons.Icon.SELECT_ARTBOARD ,
		BrushIcons.Icon.PENCIL ,
		BrushIcons.Icon.ERASER ,
		BrushIcons.Icon.EYE_DROPPER ,
		BrushIcons.Icon.FLOOD_FILL ,
		BrushIcons.Icon.REPLACE_ALL ,
		BrushIcons.Icon.SELECT_AREA ,
		BrushIcons.Icon.ADD_FRAME ,
		BrushIcons.Icon.PLACE_TILE ,
		BrushIcons.Icon.SHAPES ,
		BrushIcons.Icon.LINES ,
		BrushIcons.Icon.SUBREGION ,
		BrushIcons.Icon.SCRIPT
	};
	private final String[] entryNames = new String[ENTRIES];
	private final BrushOptionsMenu.ScriptChoice[] scriptChoices = new BrushOptionsMenu.ScriptChoice[ENTRIES];

	//the icon set of the last theme seen, found again only when the theme changes
	private UITheme iconSetTheme;
	private IconTheme iconSet = IconTheme.DEFAULT;
	private boolean iconSetFound = false;

	//views of the context's style and input, made once since every accessor call makes a new view
	private NkStyleButton buttonStyle;
	private NkStyleWindow windowStyle;
	private NkVec2 windowPadding , windowSpacing;
	private NkInput input;

	//for double clicks
	private int lastClickedEntry = -1;
	private long lastClickMillis;
	//top of the last icon laid out, where its options menu opens
	private float lastIconTopY;

	private final int[] windowSize = new int[2];

	/**
	 * Creates the brush strip.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param icons the brush icons
	 * @param lhs the LHS, which places this strip below its color panel
	 */
	public BrushStrip(Editor editor , SCNuklear nuklear , BrushIcons icons , LHSPanel lhs) {

		this.editor = editor;
		this.icons = icons;
		this.lhs = lhs;

		brushes = new CSSSBrush[] {
			Editor.theArtboardSelector ,
			Editor.thePencilBrush ,
			Editor.theEraserBrush ,
			Editor.theEyeDropper ,
			Editor.theFloodFill ,
			Editor.theReplaceAllBrush ,
			Editor.theSelectAreaBrush ,
			Editor.theAddFrameBrush ,
			Editor.theTilesBrush ,
			Editor.theShapeBrush() ,
			Editor.theLineBrush() ,
			Editor.theSubregionBrush
		};

		for(int i = 0 ; i < brushes.length ; i++) entryNames[i] = brushes[i].getClass().getSimpleName().replace("Brush" , "").replace('_' , ' ');
		entryNames[SCRIPT] = "Script Brush";

		scriptChoices[SCRIPT] = new BrushOptionsMenu.ScriptChoice(
			ScriptType.BRUSH.associatedFolderName ,
			editor::chooseScriptBrush ,
			editor::scriptBrushFileName
		);

		ui = new SCUserInterface(nuklear , "Brushes" , 0 , 300 , BUTTON_SIZE + 16 , 300);
		ui.flags = UI_BORDERED|UI_UNSCROLLABLE;
		ui.attachedLayout(this::layout);

		options = new BrushOptionsMenu(editor , nuklear , this::brushAt);

	}

	/**
	 * Returns the right edge of the strip.
	 *
	 * @return Right x coordinate of the strip.
	 */
	public int rightX() {

		return ui.positioner.rightX();

	}

	/**
	 * Returns the brush of an entry, or {@code null} for a script brush with no script chosen yet.
	 *
	 * @param entry index of an entry
	 * @return A brush, or {@code null}.
	 */
	CSSSBrush brushAt(int entry) {

		return switch(entry) {
			case SCRIPT -> Editor.theScriptBrush();
			default -> entry >= 0 && entry < brushes.length ? brushes[entry] : null;
		};

	}

	private void layout(NkContext context) {

		cacheStyle(context);
		editor.windowDimensions(windowSize);
		int[] textures = icons.textures(iconSet());

		int shown = 0;
		for(int i = 0 ; i < ENTRIES ; i++) if(showing(i)) shown++;

		//as many rows as fit above the bottom of the window, and as many columns as those rows need
		float paddingX = windowPadding.x() , paddingY = windowPadding.y() , border = windowStyle.border();
		float spacingX = windowSpacing.x() , spacingY = windowSpacing.y();
		float available = windowSize[1] - ui.positioner.topY() - Popups.GAP - 2 * paddingY - 2 * border;
		int rowsFit = Math.max(1 , (int) ((available + spacingY) / (BUTTON_SIZE + spacingY)));
		int columns = Math.max(1 , (shown + rowsFit - 1) / rowsFit);
		int rows = Math.max(1 , (shown + columns - 1) / columns);

		//applies from the next frame, since this window has begun
		ui.positioner.width((int) Math.ceil(columns * BUTTON_SIZE + (columns - 1) * spacingX + 2 * paddingX + 2 * border) + 2);
		ui.positioner.height((int) Math.ceil(rows * BUTTON_SIZE + (rows - 1) * spacingY + 2 * paddingY + 2 * border) + 4);

		try(MemoryStack stack = MemoryStack.stackPush()) {

			nk_layout_row_static(context , BUTTON_SIZE , BUTTON_SIZE , columns);

			for(int i = 0 ; i < ENTRIES ; i++) if(showing(i)) {

				CSSSBrush brush = brushAt(i);
				int texture = textures == null ? 0 : textures[entryIcons[i].ordinal()];
				String toolTip = brush != null ? brush.toolTip : "No script is chosen yet. Double click to choose one.";
				boolean selected = brush != null && editor.currentBrush() == brush;
				if(iconButton(context , stack , texture , selected , entryNames[i] , toolTip)) clicked(i , brush);

			}

		}

		//the popups were added after this strip, so they can be shown or hidden from here; the strip moves from the next frame
		ui.positioner.leftX(0).topY(lhs.layoutPopups(windowSize[1]));
		options.update(context , windowSize[1]);

	}

	private void clicked(int entry , CSSSBrush brush) {

		long now = System.currentTimeMillis();
		boolean doubleClick = entry == lastClickedEntry && now - lastClickMillis <= UIUtils.DOUBLE_CLICK_MILLIS;
		lastClickedEntry = doubleClick ? -1 : entry;
		lastClickMillis = now;

		if(brush != null) editor.setBrushTo(brush);

		if(doubleClick) {

			//a script brush with no script stays open, since its first click already opened it
			if(options.entry() == entry && brush != null) options.close();
			else openOptions(entry);

		//with no script chosen there is no brush to use yet, so the menu to choose one opens
		} else if(brush == null) openOptions(entry);
		else if(options.isOpen() && options.entry() != entry) options.close();

	}

	private void openOptions(int entry) {

		CSSSBrush brush = brushAt(entry);
		String description = brush != null ? brush.toolTip : "Choose a script to make this brush from.";
		options.open(entry , entryNames[entry] , description , scriptChoices[entry] , rightX() , (int) lastIconTopY);

	}

	/**
	 * Lays out a button showing {@code texture} at its own size, or {@code name} if {@code texture} is 0. The selected button is drawn
	 * pressed, with a border in the text color so it stands out in any theme. Hovering shows {@code name}, or {@code toolTip} while the
	 * right mouse button is held, like the other tooltips. Returns whether the button was pressed.
	 */
	private boolean iconButton(NkContext context , MemoryStack stack , int texture , boolean selected , String name , String toolTip) {

		NkRect bounds = nk_widget_bounds(context , NkRect.malloc(stack));
		boolean hovered = nk_widget_is_hovered(context);

		float border = buttonStyle.border();
		if(selected) {

			nk_style_push_style_item(context , buttonStyle.normal() , buttonStyle.active());
			nk_style_push_style_item(context , buttonStyle.hover() , buttonStyle.active());
			nk_style_push_color(context , buttonStyle.border_color() , buttonStyle.text_normal());
			buttonStyle.border(Math.max(border , 2f));

		}

		boolean pressed = nk_button_text(context , texture != 0 ? "" : name);

		if(selected) {

			buttonStyle.border(border);
			nk_style_pop_color(context);
			nk_style_pop_style_item(context);
			nk_style_pop_style_item(context);

		}

		if(pressed) lastIconTopY = bounds.y();

		if(texture != 0) {

			//centered on whole pixels so the pixel art isn't resampled
			float x = (float) Math.floor(bounds.x() + (bounds.w() - BrushIcons.SIZE) / 2f);
			float y = (float) Math.floor(bounds.y() + (bounds.h() - BrushIcons.SIZE) / 2f);
			NkRect iconBounds = nk_rect(x , y , BrushIcons.SIZE , BrushIcons.SIZE , NkRect.malloc(stack));
			NkImage image = nk_image_id(texture , NkImage.malloc(stack));
			NkColor white = NkColor.malloc(stack).set((byte) -1 , (byte) -1 , (byte) -1 , (byte) -1);
			nnk_draw_image(nnk_window_get_canvas(context.address()) , iconBounds.address() , image.address() , white.address());

		}

		if(hovered) nk_tooltip(context , toolTip != null && nk_input_is_mouse_down(input , NK_BUTTON_RIGHT) ? toolTip : name);

		return pressed;

	}

	private void cacheStyle(NkContext context) {

		if(buttonStyle != null) return;
		//the style struct is part of the context, and themes are copied into it, so these views stay valid
		buttonStyle = context.style().button();
		windowStyle = context.style().window();
		windowPadding = windowStyle.padding();
		windowSpacing = windowStyle.spacing();
		input = context.input();

	}

	private boolean showing(int entry) {

		//script brushes don't edit the palette, so they aren't shown in the palette editor
		if(entry >= brushes.length) return !editor.paletteEditing();
		//the add frame brush is only usable, and only shown, while the animation panel is open
		if(brushes[entry] == Editor.theAddFrameBrush && !editor.isAnimationPanelShowing()) return false;
		//and likewise the tiles brush with the Level Tiles panel
		if(brushes[entry] == Editor.theTilesBrush && !editor.isLevelTilesShowing()) return false;
		//the palette editor allows only the brushes that edit colors, and the subregion brush only works there
		return editor.brushAllowed(brushes[entry]);

	}

	/**
	 * Returns the icon set of the current theme. A theme without its own set, such as one a user made, uses the default set.
	 */
	private IconTheme iconSet() {

		UITheme theme = editor.currentTheme();
		if(!iconSetFound || theme != iconSetTheme) {

			iconSetTheme = theme;
			iconSet = IconTheme.forTheme(theme);
			iconSetFound = true;

		}

		return iconSet;

	}

	/**
	 * Frees the brush options menu.
	 */
	public void shutDown() {

		options.shutDown();

	}
}
