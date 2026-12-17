package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.nk_button_color;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_static;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_tooltip;
import static org.lwjgl.nuklear.Nuklear.nk_widget_is_hovered;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_content_region_size;
import static sc.core.ui.SCUIConstants.*;

import java.util.Iterator;
import java.util.List;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.AutoPalette;
import cs.csss.editor.Editor;
import cs.csss.editor.palette.ColorPalette;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.engine.Logging;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Everything about color besides the picker, opened beside the color panel by its Customize button: the channel values and their inputs
 * (added by {@link LHSPanel}), the selected color, the colors recently drawn with, the colors in the palette, and each shown
 * {@link ColorPalette}'s suggestions. Clicking a swatch selects its color, and hovering one shows its hex code.
 */
public class ColorCustomizer {

	private static final int WIDTH = 360 , SWATCH = 20 , LABEL_ROW = 20 , ROW = 30;
	private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

	private final Editor editor;
	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private boolean open = false;

	//the color the palettes last generated from, so they only generate again when it changes
	private final ChannelBuffer generatedFrom = new ChannelBuffer();
	private int generatedChannels = -1;

	//swatches per row, from the width of the window
	private int columns = 1;

	private final StringBuilder label = new StringBuilder(16);

	/**
	 * Creates the customizer, hidden.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 */
	public ColorCustomizer(Editor editor , SCNuklear nuklear) {

		this.editor = editor;
		this.nuklear = nuklear;

		ui = new SCUserInterface(nuklear , "Customize Color" , 0 , 0 , WIDTH , 300);
		ui.flags = UI_TITLED|UI_BORDERED|UI_CLOSABLE;
		//the constructor adds it; it is only added while open
		nuklear.removeUserInterface(ui);

	}

	/**
	 * Returns the window, so the LHS can add the channel inputs to it. Call {@link #addSwatches()} after them.
	 *
	 * @return The customizer's user interface.
	 */
	SCUserInterface ui() {

		return ui;

	}

	/**
	 * Adds the swatches below whatever has been added to the window so far.
	 */
	void addSwatches() {

		ui.attachedLayout(this::layoutSwatches);

	}

	/**
	 * Opens the customizer if it is closed, or closes it if it is open.
	 */
	public void toggle() {

		open = !open;

	}

	/**
	 * Returns whether the customizer is showing.
	 *
	 * @return {@code true} if it is showing.
	 */
	boolean showing() {

		return nuklear.hasUserInterface(ui);

	}

	/**
	 * Returns the right edge of the customizer.
	 *
	 * @return Right x coordinate.
	 */
	int rightX() {

		return ui.positioner.rightX();

	}

	/**
	 * Shows or hides the customizer as needed and places it beside the color panel, as tall as it, so what doesn't fit scrolls. Call every
	 * frame from a layout of an element added before it.
	 *
	 * @param panelRightX right edge of the color panel
	 * @param panelTopY top of the color panel
	 * @param panelHeight height of the color panel
	 * @param windowHeight height of the window
	 */
	void update(int panelRightX , int panelTopY , int panelHeight , int windowHeight) {

		//its close button hides it
		if(open && nuklear.hasUserInterface(ui) && ui.hidden()) open = false;

		boolean showing = open && editor.project() != null;
		Popups.sync(nuklear , ui , showing);
		if(showing) Popups.placeRightOf(ui , panelRightX , panelTopY , WIDTH , panelHeight , windowHeight);

	}

	private void layoutSwatches(NkContext context) {

		int channels = editor.project().getChannelsPerPixelOfCurrentLayer();
		ColorPixel selected = (ColorPixel) editor.selectedColorValues();
		boolean regenerate = channels != generatedChannels || !sameColor(selected , generatedFrom);
		if(regenerate) {

			generatedFrom.set(selected.r() , selected.g() , selected.b() , selected.a());
			generatedChannels = channels;

		}

		try(MemoryStack stack = MemoryStack.stackPush()) {

			float width = nk_window_get_content_region_size(context , NkVec2.malloc(stack)).x();
			float spacing = context.style().window().spacing().x();
			columns = Math.max(1 , (int) ((width + spacing) / (SWATCH + spacing)));

			nk_layout_row_dynamic(context , ROW , 2);
			nk_text(context , hex(selected , channels) , TEXT_LEFT|TEXT_CENTERED);
			nk_button_color(context , swatchColor(selected , channels , stack));

			AutoPalette recent = editor.recentColors();
			if(recent.size() > 0) {

				section(context , "Recently Used:");
				for(int i = 0 ; i < recent.size() ; i++) swatch(context , stack , recent.get(i) , channels);

			}

			List<ColorPixel> inPalette = editor.currentPaletteColorsAsList();
			if(inPalette != null && !inPalette.isEmpty()) {

				section(context , "In Palette:");
				for(int i = 0 ; i < inPalette.size() ; i++) swatch(context , stack , inPalette.get(i) , channels);

			}

			Iterator<ColorPalette> palettes = ColorPalette.palettes();
			while(palettes.hasNext()) {

				ColorPalette next = palettes.next();
				if(!next.show()) continue;

				ColorPixel[] colors = colorsOf(next , selected , channels , regenerate);
				if(colors == null || colors.length == 0) continue;

				section(context , next.name);
				for(ColorPixel x : colors) if(x != null) swatch(context , stack , x , channels);

			}

		}

	}

	private ColorPixel[] colorsOf(ColorPalette palette , ColorPixel selected , int channels , boolean regenerate) {

		if(!regenerate) return palette.get();

		//palettes can be scripts, so one that fails is skipped rather than taking the UI down
		try {

			return palette.generate(selected , channels);

		} catch(Exception e) {

			if(Engine.isDebug()) {

				Logging.sysDebugln("Color Palette generate colors failed");
				e.printStackTrace();

			}

			return null;

		}

	}

	//lays out a section's heading and begins its rows of swatches
	private void section(NkContext context , String heading) {

		nk_layout_row_dynamic(context , LABEL_ROW , 1);
		nk_text(context , heading , TEXT_LEFT|TEXT_CENTERED);
		nk_layout_row_static(context , SWATCH , SWATCH , columns);

	}

	private void swatch(NkContext context , MemoryStack stack , ColorPixel color , int channels) {

		boolean hovered = nk_widget_is_hovered(context);
		if(nk_button_color(context , swatchColor(color , channels , stack))) editor.setSelectedColor(color);
		if(hovered) nk_tooltip(context , hex(color , channels));

	}

	//the color's channels in hex: gray, gray and alpha, RGB or RGBA
	private CharSequence hex(ColorPixel color , int channels) {

		label.setLength(0);
		label.append('#');
		for(int i = 0 ; i < channels ; i++) {

			int value = Byte.toUnsignedInt(i == 0 ? color.r() : i == 1 ? color.g() : i == 2 ? color.b() : color.a());
			label.append(HEX_DIGITS[value >>> 4]).append(HEX_DIGITS[value & 0xf]);

		}

		return label;

	}

	/**
	 * Returns {@code source} as Nuklear shows it in a project with {@code channels} channels: gray projects keep gray in red and alpha in
	 * green.
	 */
	static NkColor swatchColor(ColorPixel source , int channels , MemoryStack stack) {

		if(source == null) return NkColor.malloc(stack).set((byte) 0 , (byte) 0 , (byte) 0 , (byte) 0);

		byte max = (byte) 0xff;
		return switch(channels) {
			case 1 -> NkColor.malloc(stack).set(source.r() , source.r() , source.r() , max);
			case 2 -> NkColor.malloc(stack).set(source.r() , source.r() , source.r() , source.g());
			case 3 -> NkColor.malloc(stack).set(source.r() , source.g() , source.b() , max);
			case 4 -> NkColor.malloc(stack).set(source.r() , source.g() , source.b() , source.a());
			default -> throw new IllegalArgumentException("Unexpected value: " + channels);
		};

	}

	private static boolean sameColor(ColorPixel a , ColorPixel b) {

		return a.r() == b.r() && a.g() == b.g() && a.b() == b.b() && a.a() == b.a();

	}

	/**
	 * Frees the window. It is only in Nuklear's list while open, so Nuklear doesn't free it when it shuts down.
	 */
	public void shutDown() {

		ui.shutDown();

	}
}
