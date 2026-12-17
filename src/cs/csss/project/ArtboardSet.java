/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved. 
 */
package cs.csss.project;

import java.util.List;
import java.util.Objects;
import java.util.Vector;

/**
 * Base class of objects that contain a set of artboards for a specific purpose. The two primary subclasses are {@link Animation} and {@link TileSet}.
 */
public abstract class ArtboardSet<T extends ArtboardSetPosition> {

	private String name;
	protected final List<T> frames = new Vector<>();

	ArtboardSet(String name) {

		this.name = name;

	}

	/**
	 * Returns the name of this animation.
	 * 
	 * @return Name of this animation.
	 */
	public String name() {

		return name;

	}

	/**
	 * Sets the name of this animation. Projects rename through {@link CSSSProject#renameAnimation(Animation , String)}, which keeps names
	 * unique.
	 */
	void setName(String name) {

		this.name = name;

	}

	protected abstract T newPosition(Artboard artboard);
	
	/**
	 * Puts {@code artboard} in this animation at {@code index}.
	 * 
	 * @param artboard an artboard to add 
	 * @param index the index in the animation to add {@code artboard} at
	 * @throws IndexOutOfBoundsException if {@code index} is invalid as a position to put an artboard at.
	 */
	public void putArtboard(final Artboard artboard, final int index) {
		
		validateIndex(index);		
		frames.add(index, newPosition(artboard));
		
	}

	/**
	 * Validates {@code index} as a position to insert a frame at, which may be one past the last frame.
	 */
	protected void validateIndex(final int index) {

		Objects.checkIndex(index, frames.size() + 1);

	}

	/**
	 * Validates {@code index} as the index of an existing frame.
	 */
	protected void validateExistingIndex(final int index) {

		Objects.checkIndex(index, frames.size());

	}
		
}
