package cs.csss.editor.ui;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyd;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_slider_float;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;

import java.nio.FloatBuffer;
import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.LayerPixel;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualValues;

/**
 * Picks the value brushes paint while a nonvisual layer is active, shown in the color panel in place of the color picker. Values are
 * picked by name, by bit or by number, as the layer type's kind suits, and only values the layer type accepts can be picked. The value
 * becomes the editor's selected color in the encoding of {@link NonVisualValues}, so every brush paints it unchanged.
 */
final class ValuePicker {

	static final int
		TITLE_ROW = 20 ,
		ITEM_ROW = 22 ,
		NUMBER_ROW = 30 ,
		STATUS_ROW = 20 ,
		SLIDER_ROW = 25 ,
		//named values or bits listed before the list stops and the number field is the way to pick the rest
		MAX_ITEMS = 10;

	private final Editor editor;
	private final StringBuilder label = new StringBuilder(64);
	private final ChannelBuffer encoded = new ChannelBuffer();
	private final Runnable[] refresh = new Runnable[1];
	private NonVisualLayerPrototype refreshing;

	ValuePicker(Editor editor) {

		this.editor = editor;

	}

	/**
	 * Returns whether the picker is shown, which it is while a nonvisual layer is active.
	 */
	boolean showing() {

		return editor.nonVisualLayerActive();

	}

	/**
	 * Returns the layer type of the active nonvisual layer, or {@code null} if a visual layer is active.
	 */
	NonVisualLayerPrototype type() {

		CSSSProject project = editor.project();
		Artboard current = project != null ? project.currentArtboard() : null;
		if(current == null || !(current.activeLayer() instanceof NonVisualLayer asNonVisual)) return null;
		return asNonVisual.prototype();

	}

	/**
	 * Returns how many named values or bits are listed for {@code type}.
	 */
	static int listedItems(NonVisualLayerPrototype type) {

		return switch(type.kind()) {
			case ENUMERATED -> Math.min(MAX_ITEMS , type.enumeration().entries().size());
			case FLAGS -> Math.min(MAX_ITEMS , type.bits().size());
			case SCALAR -> 0;
		};

	}

	/**
	 * Writes the heights of the rows the picker lays out for {@code type} into {@code rows} from {@code start}, and returns the index after
	 * the last.
	 */
	static int rows(NonVisualLayerPrototype type , float[] rows , int start) {

		int i = start;
		rows[i++] = TITLE_ROW;
		for(int k = 0 ; k < listedItems(type) ; k++) rows[i++] = ITEM_ROW;
		rows[i++] = NUMBER_ROW;
		rows[i++] = STATUS_ROW;
		rows[i++] = STATUS_ROW;
		rows[i++] = STATUS_ROW;
		rows[i++] = SLIDER_ROW;
		return i;

	}

	/**
	 * Lays out the picker, if a nonvisual layer is active.
	 */
	void layout(NkContext context) {

		NonVisualLayerPrototype type = type();
		if(type == null) return;

		try(MemoryStack stack = MemoryStack.stackPush()) {

			layout(context , stack , type);

		}

	}

	private void layout(NkContext context , MemoryStack stack , NonVisualLayerPrototype type) {

		long value = NonVisualValues.decode((ColorPixel) editor.selectedColorValues() , type.signed());
		//a value another layer type or a color left selected may not suit this layer type, so start from one that does
		if(!type.accepts(value)) select(value = firstValue(type));

		nk_layout_row_dynamic(context , TITLE_ROW , 1);
		nk_text(context , label().append("Values of ").append(type.UIString()) , TEXT_LEFT|TEXT_CENTERED);

		switch(type.kind()) {

			case ENUMERATED -> {

				List<NVQEnumeration.Entry> entries = type.enumeration().entries();
				for(int k = 0 ; k < listedItems(type) ; k++) {

					NVQEnumeration.Entry entry = entries.get(k);
					nk_layout_row_dynamic(context , ITEM_ROW , 1);
					CharSequence text = label().append(entry.name()).append(" (").append(entry.value()).append(')');
					if(nk_selectable_text(context , text , TEXT_LEFT|TEXT_CENTERED , toByte(stack , value == entry.value())) && type.accepts(entry.value())) {

						select(value = entry.value());

					}

				}

			}

			case FLAGS -> {

				List<FlagBit> bits = type.bits();
				for(int k = 0 ; k < listedItems(type) ; k++) {

					FlagBit bit = bits.get(k);
					boolean set = (value >>> bit.bit() & 1) != 0;
					nk_layout_row_dynamic(context , ITEM_ROW , 1);
					if(nk_checkbox_text(context , label().append(bit.name()).append(" (bit ").append(bit.bit()).append(')') , toByte(stack , set))) {

						long toggled = value ^ (1L << bit.bit());
						//a texel needs at least one flag, so the last flag can't be cleared; the eraser empties texels
						if(type.accepts(toggled)) select(value = toggled);

					}

				}

			}

			case SCALAR -> {}

		}

		nk_layout_row_dynamic(context , NUMBER_ROW , 1);
		double picked = Math.rint(nk_propertyd(context , "#Value:" , type.min() , value , type.max() , 1 , 0.25f));
		if((long) picked != value && type.accepts((long) picked)) select(value = (long) picked);

		nk_layout_row_dynamic(context , STATUS_ROW , 1);
		nk_text(context , type.appendValueText(label().append("Painting: ") , value) , TEXT_LEFT|TEXT_CENTERED);

		nk_layout_row_dynamic(context , STATUS_ROW , 1);
		nk_text(context , hovered(label().append("Under cursor: ") , type) , TEXT_LEFT|TEXT_CENTERED);

		nk_layout_row_dynamic(context , STATUS_ROW , 1);
		nk_text(context , "Opacity over the art:" , TEXT_LEFT|TEXT_CENTERED);
		nk_layout_row_dynamic(context , SLIDER_ROW , 1);
		FloatBuffer opacity = stack.floats(type.opacity());
		if(nk_slider_float(context , 0f , opacity , 1f , 0.05f)) {

			type.opacity(opacity.get(0));
			if(refreshing != type) {

				//one task per layer type, so dragging the slider doesn't make a new one each frame
				refreshing = type;
				refresh[0] = type::refreshDisplay;

			}

			editor.rendererPost(refresh[0]);

		}

	}

	/**
	 * Appends the value of the active layer's texel under the cursor, or that it is empty or off the artboard.
	 */
	private StringBuilder hovered(StringBuilder text , NonVisualLayerPrototype type) {

		Artboard current = editor.project().currentArtboard();
		float[] cursor = editor.cursorCoords();
		int x = (int) Math.floor(cursor[0] - current.leftX()) , y = (int) Math.floor(cursor[1] - current.bottomY());
		if(x < 0 || y < 0 || x >= current.width() || y >= current.height()) return text.append("off the artboard");

		LayerPixel pixel = current.activeLayer().get(x , y);
		if(pixel == null) return text.append("empty");
		return type.appendValueText(text , NonVisualValues.decode(type.dataPalette().get(pixel.lookupX , pixel.lookupY) , type.signed()));

	}

	private void select(long value) {

		NonVisualValues.encode(value , encoded);
		editor.setSelectedColor(encoded.r() , encoded.g() , encoded.b() , encoded.a());

	}

	/**
	 * Returns a value {@code type} accepts to start painting with: the first named value or bit, or the value nearest 0.
	 */
	private static long firstValue(NonVisualLayerPrototype type) {

		switch(type.kind()) {

			case ENUMERATED:
				for(NVQEnumeration.Entry x : type.enumeration().entries()) if(type.accepts(x.value())) return x.value();
				return 0;
			case FLAGS:
				return type.bits().isEmpty() ? 1 : 1L << type.bits().get(0).bit();
			default:
				return Math.clamp(0 , type.min() , type.max());

		}

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

}
