package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.NK_STATIC;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_edit_string;
import static org.lwjgl.nuklear.Nuklear.nk_image;
import static org.lwjgl.nuklear.Nuklear.nk_image_id;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_push;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_text_colored;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memCallocInt;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static sc.core.ui.SCUIConstants.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.List;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkImage;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.event.EditTextNoteEvent;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.Engine;
import cs.csss.engine.TextRasterizer;
import cs.csss.engine.TextSettings;
import cs.csss.engine.TextSettings.Alignment;
import cs.csss.project.CSSSProject;
import cs.csss.project.TextNote;
import sc.core.graphics.SCTexture;
import sc.core.ui.SCNuklear;

/**
 * Menu for making text, which is rasterized with the {@link TextRasterizer} and shown as it will be placed. The text can then be placed
 * into an artboard, where it becomes pixels of the active layer, or as a {@link TextNote} that floats outside of the artboards. The menu
 * also edits existing text notes.
 */
public class TextMenu extends Dialogue {

	private static final int
		TEXT_CAPACITY = 2048 ,
		ROW_HEIGHT = 25 ,
		MAX_SIZE = 512 ,
		MAX_SPACING = 256 ,
		PREVIEW_HEIGHT = 90;

	//settings from the last time the menu closed, kept for the rest of the session; the text is not kept
	private static TextSettings lastSettings = null;

	private static boolean open = false;

	/**
	 * Returns whether a text menu is open.
	 *
	 * @return {@code true} if a text menu is open.
	 */
	public static boolean isOpen() {

		return open;

	}

	private final Editor editor;
	private final CSSSProject project;
	private final TextNote editing;
	private final int channels;
	private final List<String> fonts;

	private final ByteBuffer text = memCalloc(TEXT_CAPACITY);
	private final IntBuffer textLength = memCallocInt(1);

	private String font;
	private int
		size ,
		red ,
		green ,
		blue ,
		alpha ,
		lineSpacing ,
		cutoff;
	private Alignment alignment;

	//the settings the current pixels were rasterized from
	private TextSettings rasterized;
	private boolean[][] pixels;

	//only touched on the render thread; the previous texture is freed one change late since the UI may still be drawing it
	private SCTexture previewTexture , oldPreviewTexture;
	private volatile int previewTextureID = -1;

	//read by the render thread
	private volatile boolean finished = false;

	/**
	 * Creates and shows a text menu.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project
	 * @param editing a text note of {@code project} to edit, or {@code null} to make new text
	 */
	public TextMenu(Editor editor , SCNuklear nuklear , CSSSProject project , TextNote editing) {

		super(nuklear , editing != null ? "Edit Text Note" : "Text");

		open = true;

		this.editor = editor;
		this.project = project;
		this.editing = editing;
		this.channels = this.project.channelsPerPixel();
		this.fonts = TextRasterizer.THE_RASTERIZER.fontNames();

		TextSettings start;
		if(editing != null) start = editing.settings();
		else if(lastSettings != null) start = lastSettings.withText("Text");
		else start = new TextSettings(
			"Text" ,
			fonts.get(0) ,
			16 ,
			TextSettings.colorOf((ColorPixel)editor.selectedColorValues() , channels) ,
			0 ,
			Alignment.LEFT ,
			TextSettings.DEFAULT_CUTOFF
		);

		font = fonts.contains(start.font()) ? start.font() : fonts.get(0);
		size = start.size();
		red = start.red();
		green = start.green();
		blue = start.blue();
		alpha = start.alpha();
		lineSpacing = start.lineSpacing();
		alignment = start.alignment();
		cutoff = start.cutoff();
		setText(start.text());

		ui.attachedLayout(context -> {

			//the note can be removed, for example by an undo, while it is being edited
			if(editing != null && !this.project.hasTextNote(editing)) {

				close();
				return;

			}

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	private void layout(NkContext context , MemoryStack stack) {

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		nk_text(context , "Text:" , TEXT_LEFT|TEXT_CENTERED);
		nk_layout_row_dynamic(context , 60 , 1);
		nk_edit_string(context , EDIT_BOX , text , textLength , TEXT_CAPACITY - 1 , SCNuklear.NO_FILTER);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_combo_begin_text(context , "Font: " + font , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , 200))) {

			for(String x : fonts) {

				nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
				if(nk_combo_item_text(context , x , TEXT_LEFT|TEXT_CENTERED)) font = x;

			}

			nk_combo_end(context);

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		size = nk_propertyi(context , "#Size:" , 1 , size , MAX_SIZE , 1 , 1f);
		lineSpacing = nk_propertyi(context , "#Line Spacing:" , -MAX_SPACING , lineSpacing , MAX_SPACING , 1 , 1f);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		cutoff = nk_propertyi(context , "#Cutoff:" , 1 , cutoff , 255 , 1 , 1f);
		if(nk_combo_begin_text(context , "Align: " + alignment.text , NkVec2.malloc(stack).set(ui.positioner.width() / 2 , 120))) {

			for(Alignment x : Alignment.values()) {

				nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
				if(nk_combo_item_text(context , x.text , TEXT_LEFT|TEXT_CENTERED)) alignment = x;

			}

			nk_combo_end(context);

		}

		colorLayout(context);

		TextSettings settings = currentSettings();
		updatePixels(settings);

		previewLayout(context , stack);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(pixels == null) {

			String message = textLength.get(0) == 0 ? "Type some text." : "This text has no pixels. Try a bigger size or lower cutoff.";
			nk_text_colored(context , message , TEXT_LEFT|TEXT_CENTERED , NkColor.malloc(stack).set((byte)0xff , (byte)0x50 , (byte)0x50 , (byte)0xff));

		} else nk_text(context , pixels[0].length + " x " + pixels.length + " pixels" , TEXT_LEFT|TEXT_CENTERED);

		boolean canPlace = pixels != null;

		//nothing happens on a press when there is nothing to place; the status line above says why
		if(editing == null) {

			nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
			if(nk_button_text(context , "Place in Artboard") && canPlace) {

				editor.floatIntoArtboard(TextRasterizer.colors(pixels , settings.colorFor(channels)));
				close();
				return;

			}

			if(nk_button_text(context , "Place as Note") && canPlace) {

				editor.placeNewTextNote(new TextNote(settings , 0 , 0 , channels));
				close();
				return;

			}

			nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);

		} else {

			nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
			if(nk_button_text(context , "Update Note") && canPlace) {

				if(!settings.equals(editing.settings())) editor.eventPush(new EditTextNoteEvent(editing , settings));
				close();
				return;

			}

		}

		if(nk_button_text(context , "Cancel")) close();

	}

	/**
	 * Lays out the color channels the project has: gray for one channel, gray and alpha for two, and red, green, blue and alpha (when the
	 * project has it) otherwise.
	 */
	private void colorLayout(NkContext context) {

		if(channels <= 2) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
			red = green = blue = nk_propertyi(context , "#Gray:" , 0 , red , 255 , 1 , 1f);
			if(channels == 2) alpha = nk_propertyi(context , "#Alpha:" , 0 , alpha , 255 , 1 , 1f);

		} else {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
			red = nk_propertyi(context , "#Red:" , 0 , red , 255 , 1 , 1f);
			green = nk_propertyi(context , "#Green:" , 0 , green , 255 , 1 , 1f);

			nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
			blue = nk_propertyi(context , "#Blue:" , 0 , blue , 255 , 1 , 1f);
			if(channels == 4) alpha = nk_propertyi(context , "#Alpha:" , 0 , alpha , 255 , 1 , 1f);

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_button_text(context , "Use Brush Color")) {

			int color = TextSettings.colorOf((ColorPixel)editor.selectedColorValues() , channels);
			red = color >>> 24;
			green = (color >> 16) & 0xff;
			blue = (color >> 8) & 0xff;
			alpha = color & 0xff;

		}

	}

	/**
	 * Shows the pixels as they will be placed, scaled up by a whole number to fit when they are small and scaled down when they are not.
	 */
	private void previewLayout(NkContext context , MemoryStack stack) {

		int textureID = previewTextureID;
		if(pixels == null || textureID == -1) {

			nk_layout_row_dynamic(context , 8 , 1);
			return;

		}

		int width = pixels[0].length , height = pixels.length;
		float room = Math.max(1 , ui.positioner.width() - 40);
		float scale = Math.min(room / width , (float)PREVIEW_HEIGHT / height);
		if(scale >= 1) scale = (float)Math.floor(scale);

		nk_layout_row_begin(context , NK_STATIC , height * scale , 1);
		nk_layout_row_push(context , width * scale);
		nk_image(context , nk_image_id(textureID , NkImage.malloc(stack)));
		nk_layout_row_end(context);

	}

	private TextSettings currentSettings() {

		String typed = memUTF8(text , textLength.get(0));
		return new TextSettings(typed , font , size , TextSettings.color(red , green , blue , alpha) , lineSpacing , alignment , cutoff);

	}

	/**
	 * Rasterizes again when the settings changed, and has the render thread remake the preview texture.
	 */
	private void updatePixels(TextSettings settings) {

		if(settings.equals(rasterized)) return;
		rasterized = settings;
		pixels = TextRasterizer.THE_RASTERIZER.rasterize(settings);

		boolean[][] newPixels = pixels;
		ColorPixel color = TextNote.rgba(settings.displayedColor(channels));

		editor.rendererPost(() -> {

			if(finished) return;

			if(oldPreviewTexture != null) oldPreviewTexture.shutDown();
			oldPreviewTexture = previewTexture;
			previewTexture = newPixels == null ? null : TextNote.textureOf(newPixels , color);
			previewTextureID = previewTexture == null ? -1 : previewTexture.textureID();

		});

	}

	private void setText(String newText) {

		ByteBuffer encoded = memUTF8(newText , false);
		int length = Math.min(encoded.remaining() , TEXT_CAPACITY - 1);
		for(int i = 0 ; i < length ; i++) text.put(i , encoded.get(i));
		textLength.put(0 , length);
		memFree(encoded);

	}

	private void close() {

		if(finished) return;
		finished = true;
		closeDialogue();

		TextSettings settings = currentSettings();
		lastSettings = settings.withText("");

		previewTextureID = -1;
		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , () -> {

			memFree(text);
			memFree(textLength);

		});

		editor.rendererPost(() -> {

			if(previewTexture != null) previewTexture.shutDown();
			if(oldPreviewTexture != null) oldPreviewTexture.shutDown();

		});

		open = false;

	}

}
