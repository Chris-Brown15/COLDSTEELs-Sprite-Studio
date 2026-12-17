/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved.
 */
package cs.csss.project;

/**
 * An artboard's place in a {@link TileSet}, with the tile's permanent ID, which exported tile sets keep (CTST spec §3.2).
 */
public class EnvironmentTile extends ArtboardSetPosition {

	private int id;

	/**
	 * Creates a tile with no ID yet; its set gives it one when it is added.
	 *
	 * @param board the artboard to use as a tile, which isn't a shallow copy
	 */
	public EnvironmentTile(Artboard board) {

		super(board);

	}

	/**
	 * Creates a tile with a known ID, for loading.
	 *
	 * @param board the artboard to use as a tile, which isn't a shallow copy
	 * @param id the tile's ID, from 1 up
	 */
	public EnvironmentTile(Artboard board , int id) {

		super(board);
		this.id = id;

	}

	/** @return the tile's permanent ID, or 0 before it joins a set */
	public int id() {

		return id;

	}

	void id(int id) {

		this.id = id;

	}

	/** @return the tile's name, which is its artboard's */
	public String name() {

		return board.name;

	}

	/** @return the tile's width in pixels */
	public int width() {

		return board.width();

	}

	/** @return the tile's height in pixels */
	public int height() {

		return board.height();

	}

}
