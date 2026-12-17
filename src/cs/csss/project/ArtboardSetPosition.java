/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved. 
 */
package cs.csss.project;

/**
 * Base class for artboard containers. Used by {@link ArtboardSet}
 */
public abstract class ArtboardSetPosition {

	protected final Artboard board;
	
	ArtboardSetPosition(Artboard board) {

		this.board = board;
	}

	/**
	 * Returns the name of the artboard belonging to this frame.
	 * 
	 * @return The name of the artboard belonging to this frame.
	 */
	public String artboardName() {
		
		return board.name;
		
	}

	/**
	 * Returns the artboard corresponding to this frame.
	 * 
	 * @return Artboard corresponding to this frame.
	 */
	public Artboard board() {
		
		return board;
		
	}
	
}
