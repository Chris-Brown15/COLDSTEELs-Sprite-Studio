package cs.csss.ui.utils;

import static org.lwjgl.nuklear.Nuklear.NK_RGB;
import static org.lwjgl.nuklear.Nuklear.nk_color_pick;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_color;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_text_colored;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkColorf;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

/**
 * Small Nuklear widgets shared by the nonvisual data dialogs and inspectors.
 */
public final class NVQWidgets {

	private NVQWidgets() {}

	/**
	 * Lays out a color swatch in the current row that opens a color picker when clicked.
	 *
	 * @param context the Nuklear context
	 * @param stack a memory stack for this frame
	 * @param rgb the current color, as {@code 0xRRGGBB}
	 * @param popupWidth width of the picker
	 * @return The color after any change.
	 */
	public static int color(NkContext context , MemoryStack stack , int rgb , float popupWidth) {

		NkColor swatch = NkColor.malloc(stack).set((byte) (rgb >>> 16) , (byte) (rgb >>> 8) , (byte) rgb , (byte) 0xff);
		if(nk_combo_begin_color(context , swatch , NkVec2.malloc(stack).set(popupWidth , 170))) {

			nk_layout_row_dynamic(context , 140 , 1);
			NkColorf picked = NkColorf.malloc(stack).set((rgb >>> 16 & 0xff) / 255f , (rgb >>> 8 & 0xff) / 255f , (rgb & 0xff) / 255f , 1f);
			if(nk_color_pick(context , picked , NK_RGB)) {

				rgb = Math.round(picked.r() * 255) << 16 | Math.round(picked.g() * 255) << 8 | Math.round(picked.b() * 255);

			}

			nk_combo_end(context);

		}

		return rgb;

	}

	/**
	 * Lays out a red line of text on its own row, for why a dialog can't finish.
	 *
	 * @param context the Nuklear context
	 * @param stack a memory stack for this frame
	 * @param problem the problem
	 */
	public static void problem(NkContext context , MemoryStack stack , String problem) {

		nk_layout_row_dynamic(context , 40 , 1);
		nk_text_colored(context , problem , TEXT_LEFT|TEXT_CENTERED , NkColor.malloc(stack).set((byte) 0xff , (byte) 0x50 , (byte) 0x50 , (byte) 0xff));

	}

	/**
	 * Lays out wrapping text on its own row.
	 *
	 * @param context the Nuklear context
	 * @param height height of the row
	 * @param text the text
	 */
	public static void note(NkContext context , int height , CharSequence text) {

		nk_layout_row_dynamic(context , height , 1);
		nk_text_wrap(context , text);

	}

}
