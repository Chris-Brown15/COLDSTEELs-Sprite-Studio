package cs.csss.project;

import java.util.Objects;

/**
 * A named rectangle of a project's palettes, where one part of a piece of art lives, such as the front of a character's torso. Subregions
 * are shared by every palette of a project's {@link PaletteSet}, may overlap one another, and never move the colors inside them. New colors
 * appended to a palette never go into a subregion, and plain drawing never finds a subregion's cells by color.
 */
public class Subregion {

	private String name;
	private int leftX , bottomY , width , height;

	/**
	 * Creates a subregion. The rectangle is clamped to a 256 by 256 palette.
	 *
	 * @param name name of the subregion
	 * @param leftX left x index of the rectangle
	 * @param bottomY bottom y index of the rectangle
	 * @param width width of the rectangle, at least 1
	 * @param height height of the rectangle, at least 1
	 */
	public Subregion(String name , int leftX , int bottomY , int width , int height) {

		this.name = Objects.requireNonNull(name);
		set(leftX , bottomY , width , height);

	}

	/**
	 * Sets the rectangle of this subregion, clamped to a 256 by 256 palette. Package access since {@link PaletteSet} must reindex after.
	 */
	void set(int leftX , int bottomY , int width , int height) {

		int max = ArtboardPalette.MAX_WIDTH;
		this.leftX = Math.clamp(leftX , 0 , max - 1);
		this.bottomY = Math.clamp(bottomY , 0 , max - 1);
		this.width = Math.clamp(width , 1 , max - this.leftX);
		this.height = Math.clamp(height , 1 , max - this.bottomY);

	}

	void name(String name) {

		this.name = Objects.requireNonNull(name);

	}

	/**
	 * Returns the name of this subregion.
	 *
	 * @return Name of this subregion.
	 */
	public String name() {

		return name;

	}

	/**
	 * Returns the left x index of this subregion.
	 *
	 * @return Left x index.
	 */
	public int leftX() {

		return leftX;

	}

	/**
	 * Returns the bottom y index of this subregion.
	 *
	 * @return Bottom y index.
	 */
	public int bottomY() {

		return bottomY;

	}

	/**
	 * Returns the width of this subregion.
	 *
	 * @return Width.
	 */
	public int width() {

		return width;

	}

	/**
	 * Returns the height of this subregion.
	 *
	 * @return Height.
	 */
	public int height() {

		return height;

	}

	/**
	 * Returns whether the cell at the given indices lies in this subregion.
	 *
	 * @param x x index of a cell
	 * @param y y index of a cell
	 * @return Whether this subregion contains the cell.
	 */
	public boolean contains(int x , int y) {

		return x >= leftX && x < leftX + width && y >= bottomY && y < bottomY + height;

	}

	@Override public String toString() {

		return name;

	}

}
