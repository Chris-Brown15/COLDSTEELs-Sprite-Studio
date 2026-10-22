package cs.csss.editor.event;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.Pixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;

/**
 * Flood fill fills a region of the artboard with the selected color.
 *
 * <p>
 * 	The modifications made to the artboard will be stored in the current layer, although the border of the fill can be from any layer.
 * 	A pixel is part of the region if the color visible at it matches the color of the clicked pixel, where an empty pixel only matches
 * 	another empty pixel.
 * </p>
 * <p>
 * 	This is a scanline fill. Starting from a seed pixel, the fill expands left and right to the ends of the matching run on that row,
 * 	records the run as a span, and pushes a seed for each matching run directly above and below it. A visited bitmap ensures each pixel
 * 	is only claimed once, and whether a color matches the clicked color is cached per palette index, so the fill is linear in the
 * 	number of pixels it touches.
 * </p>
 *
 * @author Chris Brown
 *
 */
@RenderThreadOnly public class FloodFillEvent extends CSSSEvent {

	private static final byte UNKNOWN = 0 , MATCHES = 1 , DIFFERS = 2;

	private Artboard artboard;

	private int clickedX , clickedY;

	private final Pixel activeColor , clickedPixel;

	private LayerPixel[][] priorRegion , newRegion;
	private int bottomY , leftmostX , width , height;

	/**
	 * Rows of the filled region, each stored as {@code {leftX , y , width}}.
	 */
	private final List<int[]> spans = new ArrayList<>();

	/**
	 * Whether each palette index's color matches the clicked color, indexed by {@code lookupY * 256 + lookupX}.
	 */
	private final byte[] lookupMatchesClicked = new byte[256 * 256];

	/**
	 * Creates a flood fill event.
	 *
	 * @param artboard the artboard to flood fill
	 * @param activeColor the color to fill with
	 * @param clickedX the x index of the clicked pixel
	 * @param clickedY the y index of the clicked pixel
	 */
	public FloodFillEvent(Artboard artboard , Pixel activeColor , int clickedX , int clickedY) {

		super(true , false);

		this.artboard = artboard;
		this.activeColor = activeColor;
		clickedPixel = artboard.getHighestRankingColorForLayerModification(clickedX, clickedY);
		this.clickedX = clickedX;
		this.clickedY = clickedY;

	}

	/**
	 * Returns the lookup visible at the given pixel for the purposes of the fill, or <code>null</code> if no color is there.
	 */
	private LookupPixel visibleLookup(int xIndex , int yIndex) {

		if(artboard.isActiveLayerVisual()) return artboard.getHighestRankingLookupForLayerModification(xIndex, yIndex);

		Layer active = artboard.activeLayer();
		return active.hiding() ? null : active.get(xIndex, yIndex);

	}

	/**
	 * Returns whether the pixel at the given indices is part of the region being filled.
	 */
	private boolean matchesClicked(int xIndex , int yIndex) {

		LookupPixel lookup = visibleLookup(xIndex, yIndex);

		//null means no color is present, which only matches when the clicked pixel also has no color
		if(lookup == null) return clickedPixel == null;
		if(clickedPixel == null) return false;

		int key = lookup.unsignedLookupY() * 256 + lookup.unsignedLookupX();
		if(lookupMatchesClicked[key] == UNKNOWN) {

			boolean matches = artboard.getColorFromIndicesOfPalette(lookup.unsignedLookupX(), lookup.unsignedLookupY()).compareTo(clickedPixel) == 0;
			lookupMatchesClicked[key] = matches ? MATCHES : DIFFERS;

		}

		return lookupMatchesClicked[key] == MATCHES;

	}

	/**
	 * Computes the spans of the region connected to the clicked pixel.
	 */
	private void findSpans() {

		int artboardWidth = artboard.width();
		int artboardHeight = artboard.height();

		boolean[] visited = new boolean[artboardWidth * artboardHeight];

		//stack of seed positions stored as x , y pairs
		int[] seeds = new int[64];
		int seedsSize = 0;

		seeds[seedsSize++] = clickedX;
		seeds[seedsSize++] = clickedY;

		int minX = Integer.MAX_VALUE , minY = Integer.MAX_VALUE , maxX = Integer.MIN_VALUE , maxY = Integer.MIN_VALUE;

		while(seedsSize > 0) {

			int y = seeds[--seedsSize];
			int x = seeds[--seedsSize];

			int row = y * artboardWidth;
			if(visited[row + x] || !matchesClicked(x , y)) continue;

			//expand to the ends of this row's run
			int leftX = x , rightX = x;
			while(leftX > 0 && !visited[row + leftX - 1] && matchesClicked(leftX - 1 , y)) leftX--;
			while(rightX < artboardWidth - 1 && !visited[row + rightX + 1] && matchesClicked(rightX + 1 , y)) rightX++;

			for(int i = leftX ; i <= rightX ; i++) visited[row + i] = true;
			spans.add(new int[] {leftX , y , rightX - leftX + 1});

			minX = Math.min(minX , leftX);
			maxX = Math.max(maxX , rightX);
			minY = Math.min(minY , y);
			maxY = Math.max(maxY , y);

			//seed each matching run on the rows above and below this one
			for(int adjacentY = y - 1 ; adjacentY <= y + 1 ; adjacentY += 2) {

				if(adjacentY < 0 || adjacentY >= artboardHeight) continue;
				int adjacentRow = adjacentY * artboardWidth;

				boolean inRun = false;
				for(int i = leftX ; i <= rightX ; i++) {

					boolean fillable = !visited[adjacentRow + i] && matchesClicked(i , adjacentY);
					if(fillable && !inRun) {

						if(seedsSize + 2 > seeds.length) seeds = Arrays.copyOf(seeds , seeds.length * 2);
						seeds[seedsSize++] = i;
						seeds[seedsSize++] = adjacentY;

					}

					inRun = fillable;

				}

			}

		}

		leftmostX = minX;
		bottomY = minY;
		width = maxX - minX + 1;
		height = maxY - minY + 1;

	}

	@Override public void _do() {

		//only happens the first time
		if(newRegion == null) {

			findSpans();
			if(spans.isEmpty()) return;

			priorRegion = artboard.activeLayer().get(leftmostX, bottomY, width , height);

			//resolve the fill color's palette indices once rather than once per span
			LookupPixel fillLookup = artboard.toLookup(activeColor);
			for(int[] span : spans) artboard.putColorInImage2(span[0] , span[1] , span[2] , 1 , fillLookup);

			newRegion = artboard.getRegionOfLayerPixels(leftmostX, bottomY, width, height);
			spans.clear();

		} else artboard.putColorsInImage(leftmostX , bottomY , width , height , newRegion);

	}

	@Override public void undo() {

		if(priorRegion == null) return;
		artboard.replace(leftmostX , bottomY , width , height, priorRegion);

	}

}
