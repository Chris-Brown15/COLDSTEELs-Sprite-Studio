package cs.csss.editor;

import java.util.Arrays;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * A selection made by a loop of points on pixel corners. The points are corners of the artboard's pixels, from {@code (0 , 0)} to
 * {@code (width , height)}, so no pixel is ever split by a point. Each new point is joined to the one before it by a straight line, and
 * the selection is complete once the path comes back to a point it has already visited, which closes the loop between them.
 * <p>
 * 	A pixel belongs to the selection if its center is inside the loop or exactly on its edge. A loop that crosses itself selects the
 * 	pixels covered an odd number of times.
 * </p>
 * <p>
 * 	The path can be paused between {@link #dragTo(int, int) dragTo} calls and picked up again by calling {@link #dragTo(int, int)
 * 	dragTo} with the next corner, and the last point can be taken back with {@link #undoPoint()}. For this class, the coordinates passed to
 * 	{@link #begin(Artboard, int, int) begin} and {@link #dragTo(int, int) dragTo} are corners, not pixels.
 * </p>
 */
public class LassoSelection implements PixelSelection {

	private Artboard artboard;

	//the path while it is being made
	private int[] cornerX = new int[16] , cornerY = new int[16];
	private int count;

	//the corner the cursor would add next, or -1 if it isn't over the artboard
	private int hoverX = -1 , hoverY = -1;

	private boolean closed;

	//the closed selection
	private int leftX , bottomY , width , height;
	private boolean[][] mask;

	//boundary of the mask as runs of {startX , startY , endX , endY}, relative to the bottom left of the bounds
	private int[] outline = new int[0];
	private int outlineCount;

	/**
	 * Starts a new path at a corner, replacing any selection.
	 *
	 * @param artboard the artboard the lasso is made on
	 * @param cornerX x of the corner, from 0 to the artboard's width; values outside are moved to the nearest
	 * @param cornerY y of the corner, from 0 to the artboard's height; values outside are moved to the nearest
	 */
	@Override public void begin(Artboard artboard , int cornerX , int cornerY) {

		clear();
		this.artboard = artboard;
		push(clamp(cornerX , artboard.width()) , clamp(cornerY , artboard.height()));

	}

	/**
	 * Joins the corner to the path's last point. Does nothing once the loop is closed or if there is no path.
	 * <ul>
	 * 	<li>The last point again adds nothing.</li>
	 * 	<li>The point before the last takes the last point back, as retracing a line would.</li>
	 * 	<li>An earlier point closes the loop from there to the end, dropping what came before it, unless the points of that loop are all on one line, in
	 * 		which case the path is taken back to that point.</li>
	 * </ul>
	 *
	 * @param cornerX x of the corner, clamped to the artboard
	 * @param cornerY y of the corner, clamped to the artboard
	 */
	@Override public void dragTo(int cornerX , int cornerY) {

		if(artboard == null || closed) return;

		int x = clamp(cornerX , artboard.width());
		int y = clamp(cornerY , artboard.height());

		if(cornerX(count - 1) == x && cornerY(count - 1) == y) return;

		int earlier = -1;
		for(int i = count - 2 ; i >= 0 && earlier == -1 ; i--) if(this.cornerX[i] == x && this.cornerY[i] == y) earlier = i;

		if(earlier == -1) {

			push(x , y);
			return;

		}

		//going back onto the previous point undoes the last line
		if(earlier == count - 2) {

			count--;
			return;

		}

		if(collinear(earlier)) {

			count = earlier + 1;
			return;

		}

		close(earlier);

	}

	private int cornerX(int index) {

		return cornerX[index];

	}

	private int cornerY(int index) {

		return cornerY[index];

	}

	private void push(int x , int y) {

		if(count == cornerX.length) {

			cornerX = Arrays.copyOf(cornerX , count * 2);
			cornerY = Arrays.copyOf(cornerY , count * 2);

		}

		cornerX[count] = x;
		cornerY[count++] = y;

	}

	/*
	 * Whether points first to the last all lie on one line, so a loop through them encloses nothing. The signed area can't tell, since the
	 * parts of a loop that crosses itself cancel out.
	 */
	private boolean collinear(int first) {

		long directionX = cornerX[first + 1] - cornerX[first] , directionY = cornerY[first + 1] - cornerY[first];
		for(int i = first + 2 ; i < count ; i++) {

			if(directionX * (cornerY[i] - cornerY[first]) - directionY * (cornerX[i] - cornerX[first]) != 0) return false;

		}

		return true;

	}

	/**
	 * Takes the last point back. Does nothing if the loop is closed, and clears the lasso if that was the only point.
	 */
	public void undoPoint() {

		if(artboard == null || closed) return;
		if(--count <= 0) clear();

	}

	/**
	 * Sets the corner the cursor is over, which is drawn as the line the next point would make. Pass a negative value for none.
	 *
	 * @param cornerX x of the corner under the cursor
	 * @param cornerY y of the corner under the cursor
	 */
	public void hover(int cornerX , int cornerY) {

		hoverX = cornerX;
		hoverY = cornerY;

	}

	/**
	 * Returns whether a path has been started and is not closed yet.
	 *
	 * @return {@code true} if this is part way through making a loop.
	 */
	public boolean inProgress() {

		return artboard != null && !closed;

	}

	/**
	 * Returns the number of points in the path being made.
	 *
	 * @return Number of points, 0 once the loop is closed.
	 */
	public int points() {

		return count;

	}

	/**
	 * Returns the number of straight runs the outline of the closed selection is drawn with.
	 *
	 * @return Number of outline runs, 0 if the loop isn't closed.
	 */
	public int outlineRuns() {

		return outlineCount / 4;

	}

	/*
	 * Closes the loop made by points first to the last, selecting the pixels inside it. If it contains none, the lasso is left as it was.
	 */
	private void close(int first) {

		int minX = Integer.MAX_VALUE , minY = Integer.MAX_VALUE , maxX = Integer.MIN_VALUE , maxY = Integer.MIN_VALUE;
		for(int i = first ; i < count ; i++) {

			minX = Math.min(minX , cornerX[i]);
			maxX = Math.max(maxX , cornerX[i]);
			minY = Math.min(minY , cornerY[i]);
			maxY = Math.max(maxY , cornerY[i]);

		}

		int w = maxX - minX , h = maxY - minY;
		boolean[][] filled = fill(first , minX , minY , w , h);
		if(filled == null) return;

		leftX = minX;
		bottomY = minY;
		width = w;
		height = h;
		mask = filled;
		closed = true;
		count = 0;
		cornerX = new int[16];
		cornerY = new int[16];
		hoverX = hoverY = -1;
		buildOutline();

	}

	/*
	 * Fills the pixels whose centers are inside the loop of points first to the last, or on its edge, with the even-odd rule. Pixel (column ,
	 * row) has its center at (column + 0.5 , row + 0.5), and corners are whole numbers, so which rows an edge crosses is exact. Where it
	 * crosses the row's center line is kept as a fraction of integers, so no rounding decides which pixels are included. Returns null if
	 * there are none.
	 */
	private boolean[][] fill(int first , int minX , int minY , int w , int h) {

		int n = count - first;

		int[] rowStart = new int[h + 1];
		for(int i = 0 ; i < n ; i++) {

			int a = first + i , b = first + (i + 1) % n;
			int lowRow = Math.min(cornerY[a] , cornerY[b]) - minY , highRow = Math.max(cornerY[a] , cornerY[b]) - minY;
			for(int row = lowRow ; row < highRow ; row++) rowStart[row + 1]++;

		}

		for(int row = 0 ; row < h ; row++) rowStart[row + 1] += rowStart[row];

		long[] numerator = new long[rowStart[h]];
		int[] denominator = new int[rowStart[h]];
		int[] fillAt = Arrays.copyOf(rowStart , h);

		for(int i = 0 ; i < n ; i++) {

			int a = first + i , b = first + (i + 1) % n;
			if(cornerY[a] == cornerY[b]) continue;

			//from the lower end to the upper end
			int x0 = cornerX[a] - minX , y0 = cornerY[a] - minY , x1 = cornerX[b] - minX , y1 = cornerY[b] - minY;
			if(y0 > y1) {

				int swap = x0; x0 = x1; x1 = swap;
				swap = y0; y0 = y1; y1 = swap;

			}

			int dy = y1 - y0 , dx = x1 - x0;
			for(int row = y0 ; row < y1 ; row++) {

				//twice the x where the edge crosses y = row + 0.5, as a fraction over dy
				numerator[fillAt[row]] = 2L * x0 * dy + (long)(2 * row + 1 - 2 * y0) * dx;
				denominator[fillAt[row]++] = dy;

			}

		}

		boolean[][] filled = new boolean[h][w];
		boolean any = false;

		for(int row = 0 ; row < h ; row++) {

			int from = rowStart[row] , to = rowStart[row + 1];

			//insertion sort by value, there are few crossings in a row
			for(int i = from + 1 ; i < to ; i++) {

				long num = numerator[i];
				int den = denominator[i];
				int j = i - 1;
				while(j >= from && numerator[j] * den > num * denominator[j]) {

					numerator[j + 1] = numerator[j];
					denominator[j + 1] = denominator[j];
					j--;

				}

				numerator[j + 1] = num;
				denominator[j + 1] = den;

			}

			//2 * column + 1 is twice the center of a column, which lies in [a , b] for columns ceil((a - 1) / 2) to floor((b - 1) / 2)
			for(int i = from ; i + 1 < to ; i += 2) {

				long start = -Math.floorDiv(-(numerator[i] - denominator[i]) , 2L * denominator[i]);
				long end = Math.floorDiv(numerator[i + 1] - denominator[i + 1] , 2L * denominator[i + 1]);

				for(long col = Math.max(0 , start) ; col <= Math.min(w - 1 , end) ; col++) {

					filled[row][(int)col] = true;
					any = true;

				}

			}

		}

		return any ? filled : null;

	}

	/*
	 * Finds the edges between selected and unselected pixels (and the bounds), merging neighbors into runs.
	 */
	private void buildOutline() {

		outlineCount = 0;
		outline = new int[64];

		for(int y = 0 ; y <= height ; y++) {

			int runStart = -1;
			for(int col = 0 ; col <= width ; col++) {

				boolean edge = col < width && (y > 0 && mask[y - 1][col]) != (y < height && mask[y][col]);
				if(edge && runStart == -1) runStart = col;
				if(!edge && runStart != -1) {

					addRun(runStart , y , col , y);
					runStart = -1;

				}

			}

		}

		for(int x = 0 ; x <= width ; x++) {

			int runStart = -1;
			for(int row = 0 ; row <= height ; row++) {

				boolean edge = row < height && (x > 0 && mask[row][x - 1]) != (x < width && mask[row][x]);
				if(edge && runStart == -1) runStart = row;
				if(!edge && runStart != -1) {

					addRun(x , runStart , x , row);
					runStart = -1;

				}

			}

		}

	}

	private void addRun(int startX , int startY , int endX , int endY) {

		if(outlineCount + 4 > outline.length) outline = Arrays.copyOf(outline , outline.length * 2);

		outline[outlineCount++] = startX;
		outline[outlineCount++] = startY;
		outline[outlineCount++] = endX;
		outline[outlineCount++] = endY;

	}

	@Override public void set(Artboard artboard , int leftX , int bottomY , int width , int height) {

		boolean[][] all = new boolean[Math.max(height , 0)][Math.max(width , 0)];
		for(boolean[] row : all) Arrays.fill(row , true);
		set(artboard , leftX , bottomY , width , height , all);

	}

	/**
	 * Selects the pixels of a region that {@code mask} marks. The region must already lie on the artboard.
	 *
	 * @param artboard the artboard to select on
	 * @param leftX left x index of the region
	 * @param bottomY bottom y index of the region
	 * @param width width of the region
	 * @param height height of the region
	 * @param mask which positions of the region are selected, indexed {@code [row][column]}; copied
	 */
	public void set(Artboard artboard , int leftX , int bottomY , int width , int height , boolean[][] mask) {

		int clippedLeftX = Math.max(leftX , 0);
		int clippedBottomY = Math.max(bottomY , 0);
		int clippedRightX = Math.min(leftX + width , artboard.width());
		int clippedTopY = Math.min(bottomY + height , artboard.height());

		clear();
		if(clippedRightX <= clippedLeftX || clippedTopY <= clippedBottomY) return;

		this.artboard = artboard;
		this.leftX = clippedLeftX;
		this.bottomY = clippedBottomY;
		this.width = clippedRightX - clippedLeftX;
		this.height = clippedTopY - clippedBottomY;
		this.mask = RegionMasks.clip(mask , leftX , bottomY , this.leftX , this.bottomY , this.width , this.height);
		closed = true;
		buildOutline();

	}

	@Override public void translate(int x , int y) {

		if(artboard == null || !closed) return;

		leftX = Math.max(0 , Math.min(leftX + x , artboard.width() - width));
		bottomY = Math.max(0 , Math.min(bottomY + y , artboard.height() - height));

	}

	@Override public void clear() {

		artboard = null;
		closed = false;
		count = 0;
		hoverX = hoverY = -1;
		mask = null;
		outlineCount = 0;
		leftX = bottomY = width = height = 0;

	}

	/**
	 * Returns whether the loop is closed, which is when it is a selection that can be acted on.
	 *
	 * @return {@code true} if pixels are selected.
	 */
	@Override public boolean active() {

		return closed;

	}

	@Override public boolean dragged() {

		return closed || count > 1;

	}

	@Override public boolean contains(Artboard artboard , int pixelX , int pixelY) {

		return
			closed && this.artboard == artboard &&
			pixelX >= leftX && pixelX < leftX + width &&
			pixelY >= bottomY && pixelY < bottomY + height &&
			mask[pixelY - bottomY][pixelX - leftX];

	}

	@Override public boolean[][] mask() {

		return closed ? mask : null;

	}

	@Override @RenderThreadOnly public void render(SCNanoVGFrame frame , float worldUnitsPerScreenPixel) {

		if(artboard == null) return;

		if(closed) {

			SelectionOutline.segments(frame , artboard.leftX() + leftX , artboard.bottomY() + bottomY , outline , outlineCount , worldUnitsPerScreenPixel);
			return;

		}

		SelectionOutline.path(frame , artboard.leftX() , artboard.bottomY() , cornerX , cornerY , count , hoverX , hoverY , worldUnitsPerScreenPixel);

	}

	private static int clamp(int value , int size) {

		return Math.max(0 , Math.min(value , size));

	}

	@Override public Artboard artboard() {

		return artboard;

	}

	@Override public int leftX() {

		return leftX;

	}

	@Override public int bottomY() {

		return bottomY;

	}

	@Override public int width() {

		return width;

	}

	@Override public int height() {

		return height;

	}

}
