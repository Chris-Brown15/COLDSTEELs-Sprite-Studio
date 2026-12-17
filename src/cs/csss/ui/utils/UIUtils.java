package cs.csss.ui.utils;

import static sc.core.ui.SCUIConstants.*;
import static org.lwjgl.nuklear.Nuklear.NK_SYMBOL_TRIANGLE_DOWN;
import static org.lwjgl.nuklear.Nuklear.NK_SYMBOL_TRIANGLE_RIGHT;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_input_is_mouse_hovering_rect;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyf;
import static org.lwjgl.nuklear.Nuklear.nk_slider_float;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.nio.ByteBuffer;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkTextWidthCallbackI;
import org.lwjgl.system.MemoryStack;

import sc.core.ui.SCElements.SCUI.SCLayout.SCElement;

/**
 * Utilities for UI elements.
 */
public final class UIUtils {

	/**
	 * Most milliseconds between two clicks for them to be a double click. STEEL never sends Nuklear's double click button, so panels detect
	 * double clicks themselves.
	 */
	public static final int DOUBLE_CLICK_MILLIS = 400;

	private static NkTextWidthCallbackI fontWidthGetter;
	
	/**
	 * Used to set the callback this class invokes to get the width of a string.
	 * 
	 * @param getter new text width getter
	 */
	public static void setFontWidthGetter(NkTextWidthCallbackI getter) {
		
		fontWidthGetter = getter;
		
	}
	
	/**
	 * Returns a byte pointer allocated on {@code stack} whose byte will be 1 if {@code state} is true, 0 otherwise.
	 * 
	 * @param stack stack to allocate from
	 * @param state a boolean
	 * @return A stack allocated byte pointer containing a byte representation of {@code state}.
	 */
	public static ByteBuffer toByte(MemoryStack stack , final boolean state) {
		
		return stack.bytes(state ? (byte)1 : (byte) 0);
		
	}
	
	/**
	 * Returns a stack allocated byte pointer whose byte will be 1 if {@code state} is true, 0 otherwise.
	 * 
	 * @param state a boolean
	 * @return A stack allocated byte pointer containing a byte representation of {@code state}.
	 */
	public static ByteBuffer asByte(final boolean state) {
		
		return MemoryStack.stackGet().bytes(toByte(state));
		
	}
	
	/**
	 * Convertes a boolean to a byte
	 * 
	 * @param state a boolean
	 * @return 1 if {@code state} is true, 0 otherwise.
	 */
	public static byte toByte(final boolean state) {
		
		return state ? (byte) 1 : 0;
		
	}

	/**
	 * Returns a symbol based on {@code state}.
	 * 
	 * @param state boolean representing state
	 * @return Symbol based on whether {@code state} is {@code true} or {@code false}.
	 */
	public static int toMenuSymbol(boolean state) {
		
		return state ? NK_SYMBOL_TRIANGLE_DOWN : NK_SYMBOL_TRIANGLE_RIGHT;
		
	}
	
	/**
	 * Helper for calculating the width needed to display a tooltip text.
	 * 
	 * @param widthCalc the width calculating function the current {@code CSNuklear} is using
	 * @return Width of a tooltip text.
	 */
	public static int textLength(String tooltipString) {
		
		try(MemoryStack stack = MemoryStack.stackPush()) {

			stack.UTF8(tooltipString);
			long ptr = stack.getPointerAddress();
			
			return (int) Math.ceil(fontWidthGetter.invoke(NULL, 0, ptr , tooltipString.length())) + 10;
		
		}
		
	}
	
	/**
	 * Returns whether the cursor is hovering the current UI row.
	 * 
	 * @param context Nuklear context
	 * @return {@code true} if the cursor is hovering the current UI row.
	 */
	public static boolean hovering(NkContext context) {

		try(MemoryStack stack = MemoryStack.stackPush()) {
	
			NkRect rect = NkRect.malloc(stack);
			nk_widget_bounds(context , rect);
			return nk_input_is_mouse_hovering_rect(context.input() , rect);
			
		}	
		
	}
	
	/**
	 * Sets the tooltip of any element to the cannonical tooltip show test and sets the string displayed to {@code tooltip}. 
	 *  
	 * @param element an element whose tooltip is being initialized
	 * @param tooltip text to display as the toolti of the element.
	 */
	public static void toolTip(SCElement element , String tooltip) {
		
		if(element.toolTip != null) element.toolTip.shutDown();
		int width = textLength(tooltip);		
		element.initializeToolTip(TOOLTIP_HOVERING|TOOLTIP_MOUSE_PRESSED, MOUSE_RIGHT, 0, width);
		element.toolTip.new SCDynamicRow(20).new SCText(tooltip);
		
	}
	
	//range of the slider under frame length inputs; larger values can still be typed into the number field
	private static final float SLIDER_MAX_MILLIS = 1000f;

	/**
	 * Lays out a number field and a slider below it, each on its own row, for a frame length in milliseconds. Nuklear's number field only
	 * drags when its label is dragged, not its number, so the slider gives an obvious way to drag the value.
	 * 
	 * @param context the Nuklear context
	 * @param name name of the number field, which starts with {@code #} to hide it from the label's ID
	 * @param millis current value
	 * @return The new value.
	 */
	public static float timeInput(NkContext context , String name , float millis) {

		nk_layout_row_dynamic(context , 30 , 1);
		millis = nk_propertyf(context , name , 0 , millis , 999999f , 1f , 1f);

		nk_layout_row_dynamic(context , 20 , 1);
		float[] slider = {Math.min(millis , SLIDER_MAX_MILLIS)};
		if(nk_slider_float(context , 0 , slider , SLIDER_MAX_MILLIS , 1f)) millis = slider[0];

		return millis;

	}

	private UIUtils() {}

}
