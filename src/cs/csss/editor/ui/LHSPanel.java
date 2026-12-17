package cs.csss.editor.ui;

import static sc.core.ui.SCUIConstants.*;
import static cs.csss.ui.utils.UIUtils.toolTip;

import java.util.Arrays;
import java.util.function.Function;
import static org.lwjgl.nuklear.Nuklear.NK_RGB;
import static org.lwjgl.nuklear.Nuklear.NK_RGBA;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import org.joml.Vector4f;
import org.lwjgl.nuklear.NkContext;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.ui.menus.DialogueInputBox;
import sc.core.graphics.nanovg.SCNanoVG;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout;
import sc.core.ui.SCElements.SCUI.SCLayout.SCButton;
import sc.core.ui.SCElements.SCUI.SCLayout.SCColorPicker;
import sc.core.ui.SCNuklear;
import sc.core.ui.ext.tabbed_panel.SCETab;
import sc.core.ui.ext.tabbed_panel.SCETabbedUserInterface;
import sc.core.ui.ext.unidirection_resize.SCEUnidirectionalResizeWidget;
import sc.core.ui.prefabs.SCBasicInputBox;

/**
 * The left side of the editor, in two parts. The color panel sits at the top, under the file panel, and holds the color picker and a
 * Customize button that opens the {@link ColorCustomizer} beside it with everything else about color. It is tabbed: the Colors tab shows
 * the picker, and the Palette tab shows the {@link PaintersPalette} instead, for drawing with cells of the palette. The
 * {@link BrushStrip} runs down the left edge below it, and double clicking a brush there opens its options.
 */
public class LHSPanel {

	private static final int
		LEFT = 2 ,
		TOP = 77 ,
		PANEL_WIDTH = 240 ,
		//the picker gets the 28 px (a 24 px row and its spacing) that the mode switch used to take
		PICKER_HEIGHT = 228 ,
		ROW = 30 ,
		POSITION_ROW = 20 ,
		//narrowest the user can drag the panel on the Colors tab (and the value picker), and on the Palette tab, which keeps its region list
		MIN_COLORS_WIDTH = 200 ,
		MIN_PALETTE_WIDTH = 260;

	private final SCETabbedUserInterface ui;
	private final SCNuklear nuklear;
	private final Editor editor;
	private final BrushIcons icons;
	private final ColorCustomizer customizer;
	private final PaintersPalette painters;
	//shown instead of the color picker while a nonvisual layer is active
	private final ValuePicker values;
	private BrushStrip strip;
	//the tabs, made once there is a project. The painter's palette is shown in place of the color picker while the Palette tab is selected
	private volatile SCETab colorsTab , paletteTab;

	private SCColorPicker rgbaChooser , rgbChooser;
	private TwoChannelColorPicker twoDColor;

	private byte[] previousFrameColorBuffer = new byte[4] , currentColorBuffer = new byte[4];
	//whether the value picker showed last frame, so the picker's color is selected again when it stops
	private boolean pickingValues = false;
	//row heights of the value picker, for sizing the panel, and the layer type and row count they were worked out for
	private final float[] valueRows = new float[ValuePicker.MAX_ITEMS + 8];
	private Object sizedForType = null;

	//whether the color panel was laid out this frame, which it isn't while minimized
	private boolean panelLaidOut = false , panelExpanded = true;
	//what the color panel's size has been worked out for: whether there is a project, and whether the painter's palette shows
	private int sizedFor = -1;
	private float headerHeight = 30;
	//where the strip and the animation panel begin, set each frame by layoutPopups
	private int belowPanelY = TOP;

	private final StringBuilder label = new StringBuilder(32);

	//drags the color panel's right edge
	private final SCEUnidirectionalResizeWidget resizer;
	//the widths the user dragged the Colors tab (and the value picker) and the Palette tab to, kept for the session
	private int colorsWidth = PANEL_WIDTH , paletteWidth = PaintersPalette.PANEL_WIDTH;
	//whether the resizer was updated this frame, which it isn't while its edge can't be grabbed
	private boolean resizerShown = false;

	/**
	 * Creates a left hand side panel.
	 *
	 * @param editor the editor
	 * @param nuklear Nuklear factory
	 * @param nano the NanoVG the color panel's resize triangle is drawn with
	 */
	public LHSPanel(Editor editor , SCNuklear nuklear , SCNanoVG nano) {

		this.editor = editor;
		this.nuklear = nuklear;
		icons = new BrushIcons(editor);
		customizer = new ColorCustomizer(editor , nuklear);
		painters = new PaintersPalette(editor);
		values = new ValuePicker(editor);

		ui = new SCETabbedUserInterface(nuklear , LEFT , TOP , PANEL_WIDTH , 100);
		ui.positioner.leftX(LEFT).topY(TOP).width(PANEL_WIDTH).height(100);
		ui.flags = UI_TITLED|UI_ICONIFYABLE|UI_UNSCROLLABLE;

		resizer = new SCEUnidirectionalResizeWidget(ui , nano , nuklear.interactControl() , true , false);
		resizer.setEdges(false , true , false , false);

		ui.attachedLayout(this::sizePanel);

		SCDynamicRow addProjectRow = ui.new SCDynamicRow();
		addProjectRow.new SCButton("New Project" , editor::startNewProject);
		addProjectRow.doLayout = () -> editor.project() == null;

		Engine.THE_TEMPORAL.onTrue(() -> editor.project() != null , () -> {

			colorsTab = ui.addTab("Colors");
			paletteTab = ui.addTab("Palette");

			//the customizer is about the color picker, so it closes when the painter's palette replaces it
			ui.onTabSelected(tab -> {

				if(tab == paletteTab && customizer.showing()) customizer.toggle();

			});

			SCDynamicRow rgbaColorRow = ui.new SCDynamicRow(PICKER_HEIGHT);
			SCDynamicRow rgbColorRow = ui.new SCDynamicRow(PICKER_HEIGHT);
			SCDynamicRow grayColorRow = ui.new SCDynamicRow(PICKER_HEIGHT);

			rgbaChooser = rgbaColorRow.new SCColorPicker(NK_RGBA);
			rgbChooser = rgbColorRow.new SCColorPicker(NK_RGB);
			twoDColor = new TwoChannelColorPicker(nuklear.context() , grayColorRow);

			rgbaColorRow.doLayout = () -> !values.showing() && channels() == 4;
			rgbColorRow.doLayout = () -> !values.showing() && channels() == 3;
			grayColorRow.doLayout = () -> !values.showing() && channels() <= 2;

			ui.attachedLayout(this::syncSelectedColor);
			ui.attachedLayout(context -> {

				if(values.showing()) values.layout(context);
				else if(showingPalette()) painters.layout(context);

			});

			SCDynamicRow customizeRow = ui.new SCDynamicRow(ROW);
			customizeRow.doLayout = () -> !values.showing();
			colorsTab.add(rgbaColorRow , rgbColorRow , grayColorRow , customizeRow);
			toolTip(customizeRow.new SCButton("Customize" , customizer::toggle) , "Shows color inputs, recent colors and suggested colors.");

			ui.attachedLayout(this::layoutCursorPosition);

			buildCustomizer();

			strip = new BrushStrip(editor , nuklear , icons , this);

		});

	}

	/**
	 * Adds the channel values and inputs to the customizer, then its swatches.
	 */
	private void buildCustomizer() {

		SCUserInterface customizerUI = customizer.ui();

		customizerUI.attachedLayout(context -> {

			int channels = channels();
			if(channels < 3) return;

			nk_layout_row_dynamic(context , POSITION_ROW , channels);
			nk_text(context , label().append("Red: ").append(Byte.toUnsignedInt(currentColorBuffer[0])) , TEXT_LEFT);
			nk_text(context , label().append("Green: ").append(Byte.toUnsignedInt(currentColorBuffer[1])) , TEXT_LEFT);
			nk_text(context , label().append("Blue: ").append(Byte.toUnsignedInt(currentColorBuffer[2])) , TEXT_LEFT);
			if(channels == 4) nk_text(context , label().append("Alpha: ").append(Byte.toUnsignedInt(currentColorBuffer[3])) , TEXT_LEFT);

		});

		SCDynamicRow grayRow = customizerUI.new SCDynamicRow(ROW) ; grayRow.doLayout = () -> channels() == 1 || channels() == 2;
		SCDynamicRow rgbRow = customizerUI.new SCDynamicRow(ROW) ; rgbRow.doLayout = () -> channels() >= 3;
		SCDynamicRow alphaRow1 = customizerUI.new SCDynamicRow(ROW) ; alphaRow1.doLayout = () -> channels() == 4;
		SCDynamicRow alphaRow2 = customizerUI.new SCDynamicRow(ROW) ; alphaRow2.doLayout = () -> channels() == 2;
		colorInput("Gray" , 0 , grayRow);
		colorInput("Alpha" , 1 , alphaRow2);
		colorInput("Red" , 0 , rgbRow);
		colorInput("Green" , 1 , rgbRow);
		colorInput("Blue" , 2 , rgbRow);
		colorInput("Alpha" , 3 , alphaRow1);

		SCDynamicRow wholeColorButtonRow = customizerUI.new SCDynamicRow(ROW) ; wholeColorButtonRow.doLayout = () -> channels() > 1;
		wholeColorButtonRow.new SCButton("Input Whole Color" , this::startWholeColorInput);

		customizer.addSwatches();

	}

	/**
	 * Sizes the color panel for what it shows. Its first element, so it only runs while the panel isn't minimized.
	 */
	private void sizePanel(NkContext context) {

		panelLaidOut = true;

		boolean hasProject = editor.project() != null;
		NonVisualLayerPrototype valueType = hasProject ? values.type() : null;
		int sizeFor = !hasProject ? 0 : valueType != null ? 3 + ValuePicker.listedItems(valueType) : showingPalette() ? 2 : 1;
		if(sizeFor == sizedFor && valueType == sizedForType) return;

		if(valueType != null) {

			//the value picker replaces the mode switch and the color picker
			int count = ValuePicker.rows(valueType , valueRows , 0);
			valueRows[count++] = POSITION_ROW;
			ui.positioner.width(colorsWidth);
			ui.positioner.height(Popups.windowHeight(context , true , valueRows , count));
			headerHeight = Popups.headerHeight(context);
			sizedFor = sizeFor;
			sizedForType = valueType;
			return;

		}

		float[] rows = switch(sizeFor) {
			case 0 -> new float[] {ROW};
			case 1 -> new float[] {PICKER_HEIGHT , ROW , POSITION_ROW};
			default -> new float[] {PaintersPalette.HEADER_ROW ,PaintersPalette.RECENT_ROW , PaintersPalette.BODY_ROW , POSITION_ROW};
		};

		sizedForType = null;
		//each tab has the width the user last dragged it to
		ui.positioner.width(sizeFor == 2 ? paletteWidth : colorsWidth);
		ui.positioner.height(Popups.windowHeight(context , true , rows , rows.length));
		headerHeight = Popups.headerHeight(context);
		sizedFor = sizeFor;

	}

	//whether the Palette tab is selected, so the painter's palette replaces the color picker
	private boolean showingPalette() {

		SCETab palette = paletteTab;
		return palette != null && palette.selected();

	}

	/**
	 * Returns whether the painter's palette is shown in place of the color picker.
	 *
	 * @return Whether the painter's palette is showing.
	 */
	public boolean paintersPaletteShowing() {

		return showingPalette() && editor.project() != null && panelExpanded && !values.showing();

	}

	/**
	 * Reads the picker and, if it changed since last frame, makes its color the selected one.
	 */
	private void syncSelectedColor(NkContext context) {

		//while values are picked the selected color holds a value, which the color picker must not replace
		if(values.showing()) {

			if(!pickingValues && customizer.showing()) customizer.toggle();
			pickingValues = true;
			return;

		}

		twoDColor.hasAlpha = channels() == 2;
		colors(currentColorBuffer);

		//back from picking values, the color picker's color is the selected color again
		if(pickingValues) {

			pickingValues = false;
			editor.setSelectedColor(currentColorBuffer[0], currentColorBuffer[1], currentColorBuffer[2], currentColorBuffer[3]);

		} else if(!Arrays.equals(previousFrameColorBuffer, currentColorBuffer)) {

			editor.setSelectedColor(currentColorBuffer[0], currentColorBuffer[1], currentColorBuffer[2], currentColorBuffer[3]);

		}

		System.arraycopy(currentColorBuffer , 0 , previousFrameColorBuffer , 0 , previousFrameColorBuffer.length);

	}

	/**
	 * Lays out the pixel of the current artboard under the cursor.
	 */
	private void layoutCursorPosition(NkContext context) {

		CSSSProject project = editor.project();
		Artboard current = project != null ? project.currentArtboard() : null;
		if(current == null) return;

		nk_layout_row_dynamic(context , POSITION_ROW , 2);

		int[] indices = current.worldToPixelIndices(editor.cursorCoords());
		boolean xInBounds = indices[0] >= 0 && indices[0] < current.width() , yInBounds = indices[1] >= 0 && indices[1] < current.height();
		nk_text(context , xInBounds ? label().append("X: ").append(indices[0]) : label().append("X: OoB") , TEXT_LEFT|TEXT_CENTERED);
		nk_text(context , yInBounds ? label().append("Y: ").append(indices[1]) : label().append("Y: OoB") , TEXT_LEFT|TEXT_CENTERED);

	}

	/**
	 * Places the strip below the color panel, or below its title bar while it is minimized, and shows and places the customizer beside the
	 * color panel. Called by the strip's layout, which comes after the color panel's and before the customizer's.
	 *
	 * @param windowHeight height of the window
	 * @return Top of the strip.
	 */
	int layoutPopups(int windowHeight) {

		panelExpanded = panelLaidOut;
		panelLaidOut = false;

		customizer.update(ui.positioner.rightX() , ui.positioner.topY() , ui.positioner.height() , windowHeight);

		int bottom = panelExpanded ? ui.positioner.bottomY() : ui.positioner.topY() + (int) Math.ceil(headerHeight);
		belowPanelY = bottom + Popups.GAP;
		return belowPanelY;

	}

	/**
	 * Returns the y coordinate just below the color panel, or below its title bar while it is minimized, where the brush strip begins.
	 *
	 * @return Y coordinate below the color panel.
	 */
	public int belowColorPanelY() {

		return belowPanelY;

	}

	/**
	 * Returns the right edge of the brush strip, or of the color panel before there is a strip.
	 *
	 * @return Right x coordinate of the strip.
	 */
	public int stripRightX() {

		return strip != null ? strip.rightX() : ui.positioner.rightX();

	}

	/**
	 * Updates the color panel's resizer, which drags its right edge and draws the triangle while the cursor is near it. The width is kept
	 * per tab and clamped so the panel stops short of the right side panel. Call it after Nuklear has rendered, so the triangle is drawn over
	 * the UI.
	 *
	 * @param context the Nuklear context
	 * @param rhsLeftX left edge of the right side panel
	 * @param blocked whether another resizer is dragging, so this one must not take the press
	 */
	@RenderThreadOnly public void updateResizer(NkContext context , int rhsLeftX , boolean blocked) {

		//not while minimized, before the tabs exist, while the customizer sits against the edge, or while another edge is dragged
		resizerShown = !blocked && panelExpanded && editor.project() != null && !customizer.showing();
		if(!resizerShown) return;

		boolean palette = sizedFor == 2;
		int min = palette ? MIN_PALETTE_WIDTH : MIN_COLORS_WIDTH;
		resizer.setMinimumSize(min , 0);
		resizer.update(context);
		if(!resizer.dragging()) return;

		int max = Math.max(min , rhsLeftX - Popups.GAP - ui.positioner.leftX());
		int width = Math.min(ui.positioner.width() , max);
		ui.positioner.width(width);

		if(palette) paletteWidth = width;
		else colorsWidth = width;

	}

	/**
	 * Returns whether the cursor is at the color panel's right edge or dragging it, so a press there is meant for the resizer and not for the
	 * canvas under it.
	 *
	 * @return Whether the color panel's resizer is hovered or dragging.
	 */
	public boolean resizerEngaged() {

		return resizerShown && (resizer.hovering() || resizer.dragging());

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

	private void colorInput(final String color , int index , SCLayout layout) {

		SCButton button = layout.new SCButton("Input " + color , () -> {

			boolean hexWhenStarted = editor.colorInputsAreHex();

			SCBasicInputBox box = new SCBasicInputBox(
				nuklear ,
				"Input " + color + " Value" ,
				null ,
				"Accept" ,
				hexWhenStarted ? SCNuklear.HEX_FILTER : SCNuklear.DECIMAL_FILTER ,
				res -> {

				if(res.length() == 0) return;

				int value = hexWhenStarted ? Integer.parseInt(res, 16) : Integer.parseInt(res);

				if(channels() < 3) {

					if(index == 0) twoDColor.gray = (short)value;
					else twoDColor.alpha = (short)value;

				} else {

					byte[] colors = colors();
					colors[index] = (byte) value;
					rgbPicker().setColor(colors[0], colors[1], colors[2], channels() == 4 ? colors[3] : (byte)0xff);

				}

			} , hexWhenStarted ? 3 : 4);

			box.ui.positioner.widthRatio(.2f).heightRatio(.16f).xRatio(.25f).yRatio(.25f);

		});

		if(!color.equals("Alpha")) toolTip(button , "Input a " + color + " value directly, in hex.");
		else toolTip(button , "Input an " + color + " value directly, in hex.");

	}

	/**
	 * Creates and returns an array of colors.
	 *
	 * @param colors destination for color values
	 * @return {@code colors} after writing.
	 */
	public byte[] colors(byte[] colors) {

		if(channels() > 2) {

			Vector4f colorVector = new Vector4f(rgbPicker().colorAsFloats());
			for(int i = 0 ; i < colors.length ; i++) colors[i] = (byte) (colorVector.get(i) * 255);
			return colors;

		} else {

			colors[0] = (byte) twoDColor.gray;
			if(channels() == 2) colors[1] = (byte) twoDColor.alpha;
			else colors[1] = 0;
			return colors;

		}

	}

	/**
	 * Gets and returns the active color.
	 *
	 * @return The color selected by the color picker.
	 */
	public byte[] colors() {

		return colors(new byte[channels()]);

	}

	/**
	 * Sets the color of the color picker.
	 *
	 * @param pixel a new color
	 */
	public void setColor(ColorPixel pixel) {

		setColor(pixel.r() , pixel.g() , pixel.b() , pixel.a());

	}

	/**
	 * Sets the color of the color picker.
	 *
	 * @param pixel a new color
	 */
	public void setColor(byte r , byte g, byte b, byte a) {

		if(channels() <= 2) {

			twoDColor.gray = (short) Byte.toUnsignedInt(r);
			if(channels() == 2) twoDColor.alpha = (short) Byte.toUnsignedInt(g);

		} else rgbPicker().setColor(r , g, b, a);

	}

	/**
	 * Returns the left X coordinate of the LHS.
	 *
	 * @return Left x coordinate of the LHS.
	 */
	public int leftX() {

		return 0;

	}

	/**
	 * Returns the top Y coordinate of the LHS, the top of the color panel.
	 *
	 * @return Top y coordinate of the LHS.
	 */
	public int topY() {

		return ui.positioner.topY();

	}

	/**
	 * Returns the width of the LHS, from the left edge of the window to its right edge.
	 *
	 * @return Width of the LHS.
	 */
	public int width() {

		return rightX();

	}

	/**
	 * Returns the height of the color panel.
	 *
	 * @return Height of the color panel.
	 */
	public int height() {

		return ui.positioner.height();

	}

	/**
	 * Returns the right x coordinate of the LHS: the color panel's right edge, or the brush strip's while the color panel is minimized, or
	 * the customizer's while it is showing, so the canvas to the right of it is clear.
	 *
	 * @return Right X coordinate.
	 */
	public int rightX() {

		int stripRight = strip != null ? strip.rightX() : 0;
		int right = panelExpanded ? Math.max(ui.positioner.rightX() , stripRight) : stripRight;
		return customizer.showing() ? Math.max(right , customizer.rightX()) : right;

	}

	/**
	 * Returns the bottom y coordinate of the color panel.
	 *
	 * @return Bottom Y coordinate.
	 */
	public int bottomY() {

		return ui.positioner.bottomY();

	}

	private SCColorPicker rgbPicker() {

		return channels() == 4 ? rgbaChooser : rgbChooser;

	}

	private int channels() {

		return editor.project().getChannelsPerPixelOfCurrentLayer();

	}

	private void startWholeColorInput() {

		boolean hexWhenStarted = editor.colorInputsAreHex();
		int channels = editor.project().getChannelsPerPixelOfCurrentLayer();
		int charsPerChannel = hexWhenStarted ? 2 : 3;

		int totalChars = channels * charsPerChannel;
		new DialogueInputBox(
			nuklear ,
			"Input Color Code" ,
			.4f ,
			.4f ,
			totalChars + 1 ,
			hexWhenStarted ? SCNuklear.HEX_FILTER : SCNuklear.DECIMAL_FILTER ,
			res -> {

				if(res.length() == 0) return;

				int red , green , blue , alpha;

				if(res.length() < 4 * charsPerChannel) {

					StringBuilder append = new StringBuilder(res);
					while(append.length() < totalChars) append.append('0');
					res = append.toString();

				}

				Function<String , Integer> parse = (input) -> Integer.parseInt(input , hexWhenStarted ? 16 : 10);
				red = parse.apply(res.substring(0, charsPerChannel));
				green = parse.apply(res.substring(charsPerChannel, 2 * charsPerChannel));
				blue = parse.apply(res.substring(2 * charsPerChannel, 3 * charsPerChannel));
				alpha = parse.apply(res.substring(3 * charsPerChannel, 4 * charsPerChannel));
				if(channels == 3) alpha = 255;

				switch(channels) {
					case 1 -> twoDColor.gray = (short) red;
					case 2 -> {

						twoDColor.gray = (short)red;
						twoDColor.alpha = (short)green;

					}

					default -> rgbPicker().setColor(red / 255f, green / 255f , blue / 255f , alpha / 255f);
				}

		});

	}

	/**
	 * Frees what Nuklear doesn't: the customizer and brush options windows, which are kept out of its list while closed, and the painter's
	 * palette's colors.
	 */
	public void shutDown() {

		customizer.shutDown();
		painters.shutDown();
		if(strip != null) strip.shutDown();

	}
}
