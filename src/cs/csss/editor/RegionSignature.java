package cs.csss.editor;

import java.util.Arrays;
import java.util.HashMap;

import cs.csss.engine.LookupPixel;

/**
 * Gives every position of a lifted region a number that says what is there across all the layers lifted, so positions with the same
 * pixel in every layer share a number.
 */
public final class RegionSignature {

	private RegionSignature() {}

	private record Key(int[] values) {

		@Override public boolean equals(Object other) {

			return other instanceof Key key && Arrays.equals(values , key.values);

		}

		@Override public int hashCode() {

			return Arrays.hashCode(values);

		}

	}

	/**
	 * Works out the signature of a region.
	 *
	 * @param grids the pixels of each layer, indexed {@code [layer][row][column]}; a {@code null} grid is a layer with nothing in it
	 * @param width width of the region
	 * @param height height of the region
	 * @return Row major from the bottom left, a number for each position that is the same for positions with the same lookups in every
	 * 		   layer, or -1 where no layer has a pixel.
	 */
	public static int[] of(LookupPixel[][][] grids , int width , int height) {

		int[] signature = new int[width * height];
		HashMap<Key , Integer> numbers = new HashMap<>();

		for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

			int[] values = new int[grids.length];
			boolean any = false;

			for(int layer = 0 ; layer < grids.length ; layer++) {

				LookupPixel pixel = grids[layer] == null ? null : grids[layer][row][col];
				//-1 is a position with no pixel, which no lookup can be
				values[layer] = pixel == null ? -1 : pixel.unsignedLookupY() << 16 | pixel.unsignedLookupX();
				any |= pixel != null;

			}

			signature[row * width + col] = any ? numbers.computeIfAbsent(new Key(values) , _ -> numbers.size()) : -1;

		}

		return signature;

	}

}
