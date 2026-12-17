/**
 * Copyright 2025, All Rights Reserved.
 * ————————————————————————————————————
 * This file and any accompanying files
 * belong to STEEL Softworks, LLC. Do 
 * not distribute these files without 
 * permission from Chris Brown, owner 
 * of STEEL Softworks, at 
 * chris@steelsoftworks.net
 * ————————————————————————————————————
 */
package cs.csss.editor;

import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * Stores the colors most recently used to draw, newest first and without repeats. A color is added when a brush puts it on an artboard,
 * not when it is picked, so dragging the color picker doesn't fill this with every color it passes. Main thread only.
 */
public class AutoPalette {

	/**
	 * Most colors kept.
	 */
	public static final int CAPACITY = 15;

	private final ChannelBuffer[] colors = new ChannelBuffer[CAPACITY];
	private int size = 0;

	/**
	 * Creates an empty list of recent colors.
	 */
	public AutoPalette() {

		for(int i = 0 ; i < CAPACITY ; i++) colors[i] = new ChannelBuffer();

	}

	/**
	 * Makes {@code color} the most recent color, moving it to the front if it was already present.
	 *
	 * @param color a color that was just drawn with
	 */
	public void use(ColorPixel color) {

		if(color == null) return;

		int index = indexOf(color);
		//already the newest, which is the case for every frame of a stroke after the first
		if(index == 0) return;

		//the colors before it, or every color if it's new, move back one; a new color pushes out the oldest when full
		int last = index == -1 ? Math.min(size , CAPACITY - 1) : index;
		ChannelBuffer reused = colors[last];
		System.arraycopy(colors , 0 , colors , 1 , last);
		colors[0] = reused;
		reused.set(color.r() , color.g() , color.b() , color.a());
		if(index == -1 && size < CAPACITY) size++;

	}

	/**
	 * Removes every color.
	 */
	public void clear() {

		size = 0;

	}

	/**
	 * Returns the number of colors stored.
	 *
	 * @return Number of colors.
	 */
	public int size() {

		return size;

	}

	/**
	 * Returns the color at {@code index}, where 0 is the most recent.
	 *
	 * @param index index of a color, less than {@link #size()}
	 * @return A color.
	 */
	public ColorPixel get(int index) {

		if(index < 0 || index >= size) throw new IndexOutOfBoundsException(index);
		return colors[index];

	}

	private int indexOf(ColorPixel color) {

		for(int i = 0 ; i < size ; i++) {

			ChannelBuffer x = colors[i];
			if(x.r() == color.r() && x.g() == color.g() && x.b() == color.b() && x.a() == color.a()) return i;

		}

		return -1;

	}

}
