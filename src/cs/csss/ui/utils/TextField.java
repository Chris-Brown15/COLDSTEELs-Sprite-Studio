package cs.csss.ui.utils;

import static org.lwjgl.nuklear.Nuklear.nk_edit_string;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memCallocInt;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static sc.core.ui.SCUIConstants.EDIT_FIELD;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import org.lwjgl.nuklear.NkContext;

import sc.core.ui.SCNuklear;

/**
 * The native buffers of a one line text field Nuklear edits. The text is decoded only when it changes, so reading it each frame doesn't
 * allocate. Call {@link #free()} once the field's window no longer lays it out, deferred if that is this frame.
 */
public final class TextField {

	private final int capacity;
	private final ByteBuffer buffer;
	private final IntBuffer length = memCallocInt(1);
	private String text = "";
	private int decodedLength = 0 , decodedHash = 0;

	/**
	 * Creates a text field.
	 *
	 * @param text its starting text
	 * @param capacity most bytes of UTF-8 it holds
	 */
	public TextField(String text , int capacity) {

		this.capacity = capacity;
		buffer = memCalloc(capacity);
		set(text);

	}

	/**
	 * Replaces the field's text, cut short if it doesn't fit.
	 *
	 * @param text new text
	 */
	public void set(String text) {

		ByteBuffer encoded = memUTF8(text , false);
		int size = Math.min(encoded.remaining() , capacity - 1);
		for(int i = 0 ; i < size ; i++) buffer.put(i , encoded.get(i));
		length.put(0 , size);
		memFree(encoded);

	}

	/**
	 * Lays out the field in the current row.
	 *
	 * @param context the Nuklear context
	 */
	public void layout(NkContext context) {

		nk_edit_string(context , EDIT_FIELD , buffer , length , capacity - 1 , SCNuklear.NO_FILTER);

	}

	/**
	 * Returns the field's text.
	 *
	 * @return The text.
	 */
	public String text() {

		int size = length.get(0);
		int hash = 1;
		for(int i = 0 ; i < size ; i++) hash = hash * 31 + buffer.get(i);
		if(size != decodedLength || hash != decodedHash) {

			text = memUTF8(buffer , size);
			decodedLength = size;
			decodedHash = hash;

		}

		return text;

	}

	/**
	 * Frees the field's buffers.
	 */
	public void free() {

		memFree(buffer);
		memFree(length);

	}

}
