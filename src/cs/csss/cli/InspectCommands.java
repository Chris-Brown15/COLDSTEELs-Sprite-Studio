package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.LayerPixel;
import cs.csss.project.VisualLayer;

/**
 * Commands that read an artboard's pixels as text, for agents that can't measure an image precisely by looking at it. {@code -find-sprites}
 * lists the boxes around separate pieces of art and suggests a Break Apart for them; {@code -dump} prints a region as a map of one symbol
 * per color. Both read what an export shows, the visible layers composited with the shown palette, or one visual layer, and change nothing.
 */
final class InspectCommands {

	private static final String AREA = "Inspect";

	/**
	 * The most pixels {@code -dump} prints without {@code -no-limit}: 128 x 128.
	 */
	static final int DUMP_LIMIT = 128 * 128;

	/**
	 * The most separate pieces {@code -find-sprites} works with, so noise or a photograph can't stall the session.
	 */
	static final int PIECE_LIMIT = 50_000;

	//symbols for colors in a dump: no digits, which the ruler and row numbers use, and no '.', which is transparent
	private static final String SYMBOLS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ!$%&*+?@^~=<>";

	private InspectCommands() {}

	static void register() {

		CliCommands.add(AREA , "-find-sprites" , "ARTBOARD" , "Lists the box around each separate piece of art, grouped into rows, and suggests a -break-apart for them.")
			.option("-region" , "X Y W H" , "Looks only in this region; positions are from the artboard's top left. The whole artboard by default.")
			.option("-layer" , "NAME" , "Reads one visual layer, hidden or not, instead of what the visible layers show together.")
			.option("-merge-gap" , "N" , "Also joins pieces whose boxes are N pixels apart or closer, such as a weapon held away from a body; 0 by default.")
			.option("-no-merge" , "" , "Doesn't join pieces whose boxes overlap, which are joined by default.")
			.option("-min-pixels" , "N" , "Leaves out pieces of fewer than N pixels, after joining; 1 by default.")
			.details(
				"A piece is pixels that aren't transparent and touch, corners included. Boxes are X Y W H from the artboard's top left. " +
				"Pieces whose boxes overlap vertically form a row. It also looks for the grid the sheet was laid out on, one in which " +
				"every sprite is inside its own cell, and lists the occupied cells. suggest: gives a -break-apart cutting that grid's " +
				"cells; suggest by rows: one fitted to each row, when every row is evenly spaced. Add a -to option to each -group. " +
				"Every box was checked to fit, but other art may reach into a cell, so look at the result or -dump a cell to be sure."
			)
			.run(InspectCommands::findSprites);

		CliCommands.add(AREA , "-dump" , "ARTBOARD" , "Prints a region's pixels as text: a key of colors, then one row of symbols per row of pixels.")
			.option("-region" , "X Y W H" , "The region to print; positions are from the artboard's top left. The whole artboard by default.")
			.option("-layer" , "NAME" , "Reads one visual layer, hidden or not, instead of what the visible layers show together.")
			.option("-trim" , "" , "Cuts the region down to the box around its art first.")
			.option("-no-limit" , "" , "Prints more than " + DUMP_LIMIT + " pixels (128 x 128).")
			.details(
				". is transparent. Colors get a letter or symbol each, in the order they first appear, or two per pixel when there are " +
				"more than " + SYMBOLS.length() + ". Key colors are always #RRGGBBAA. A ruler above the rows and each row's number give " +
				"positions from the artboard's top left, so they can go straight into -region, -break-apart and -text."
			)
			.run(InspectCommands::dump);

	}

	/*
	 * A region of an artboard, from its top left.
	 */
	private record Region(int x , int y , int width , int height) {

		int area() {

			return width * height;

		}

		String text() {

			return x + " " + y + " " + width + " " + height;

		}

	}

	/*
	 * The box around a piece of art, from the artboard's top left; right and bottom are exclusive.
	 */
	private static final class Box {

		int left , top , right , bottom , pixels;
		//its number in the listing, from 1
		int number;

		Box(int left , int top , int right , int bottom , int pixels) {

			this.left = left;
			this.top = top;
			this.right = right;
			this.bottom = bottom;
			this.pixels = pixels;

		}

		int width() {

			return right - left;

		}

		int height() {

			return bottom - top;

		}

		//empty pixels between the boxes on the farther apart axis, or a negative number if they overlap
		int distance(Box other) {

			int dx = Math.max(other.left - right , left - other.right);
			int dy = Math.max(other.top - bottom , top - other.bottom);
			return Math.max(dx , dy);

		}

		void absorb(Box other) {

			left = Math.min(left , other.left);
			top = Math.min(top , other.top);
			right = Math.max(right , other.right);
			bottom = Math.max(bottom , other.bottom);
			pixels += other.pixels;

		}

		String text() {

			return left + " " + top + " " + width() + " " + height();

		}

	}

	/*
	 * A row of boxes, sorted left to right, and the band of the artboard it covers.
	 */
	private record Row(List<Box> boxes , int top , int bottom) {

		int height() {

			return bottom - top;

		}

	}

	/*
	 * Evenly spaced selectors along one line: where the first starts, their size, and the gap between them.
	 */
	private record Spacing(int start , int size , int gap) {}

	/*
	 * Cells along one axis of a grid: where the first starts, their size, how many there are up to the last box, and how much it is
	 * preferred, 0 best: starting at 0 with a size that divides the artboard, then starting at 0, then anything.
	 */
	private record Axis(int start , int size , int count , int tier) {}

	/*
	 * A grid in which every box is inside one cell and no cell holds two boxes, and the box in each occupied cell, by row then column.
	 */
	private record Grid(Axis columns , Axis rows , Map<Long , Box> cells) {

		Box at(int row , int column) {

			return cells.get((long) row * columns.count() + column);

		}

	}

	/**
	 * The largest cell size {@code -find-sprites} tries for a grid, in pixels.
	 */
	static final int GRID_LIMIT = 1024;

	/**
	 * The most boxes {@code -find-sprites} looks for a grid in, which keeps a sheet of thousands of specks quick.
	 */
	static final int GRID_BOXES = 5000;

	/**
	 * The most empty cells a grid's suggestion removes by name with {@code -remove-cell}; past this it uses {@code -skip-empty}.
	 */
	static final int REMOVE_CELL_LIMIT = 20;

	//how many of the most preferred sizes and starts of each axis are paired up
	private static final int AXIS_CANDIDATES = 40;

	private static String findSprites(CliContext context , Invocation invocation) {

		Artboard artboard = context.artboard(invocation.value(0));
		Region region = region(artboard , invocation);
		int[] pixels = read(context , artboard , invocation , region);

		List<Box> boxes = pieces(pixels , region);
		if(!invocation.has("-no-merge") || invocation.has("-merge-gap")) merge(boxes , invocation.optionInteger("-merge-gap" , 0 , 100_000 , 0) , invocation.has("-no-merge"));

		int minimum = invocation.optionInteger("-min-pixels" , 1 , Integer.MAX_VALUE , 1);
		int dropped = 0;
		for(Iterator<Box> x = boxes.iterator() ; x.hasNext() ; ) if(x.next().pixels < minimum) {

			x.remove();
			dropped++;

		}

		String where = quote(artboard.name) + " " + region.text();
		if(boxes.isEmpty()) return "no art found in " + where + (dropped > 0 ? "; " + dropped + " smaller pieces left out" : "");

		List<Row> rows = rows(boxes);
		int widest = 0 , tallest = 0;
		for(Box x : boxes) {

			widest = Math.max(widest , x.width());
			tallest = Math.max(tallest , x.height());

		}

		context.print("sprites: " + where + ": " + boxes.size() + " in " + rows.size() + " row" + (rows.size() == 1 ? "" : "s") + "; the largest box is " + widest + " x " + tallest + "; boxes are X Y W H from the top left");
		int number = 1;
		List<Spacing> spacings = new ArrayList<>();
		for(int i = 0 ; i < rows.size() ; i++) {

			Row row = rows.get(i);
			Spacing spacing = spacing(row , artboard.width());
			spacings.add(spacing);

			String evenly = spacing == null ?
				"not evenly spaced" :
				"evenly spaced, selectors of " + spacing.size() + " x " + row.height() + " from x " + spacing.start() + " with a gap of " + spacing.gap();

			context.print("row " + (i + 1) + ": y " + row.top() + ", height " + row.height() + ", " + row.boxes().size() + " sprite" + (row.boxes().size() == 1 ? "" : "s") + ", " + evenly);
			for(Box x : row.boxes()) {

				x.number = number++;
				context.print("  sprite " + x.number + ": " + x.text() + " (" + pixels(x.pixels) + ")");

			}

		}

		Grid grid = boxes.size() >= 2 && boxes.size() <= GRID_BOXES ? grid(boxes , artboard) : null;
		if(grid != null) printGrid(context , grid);
		else if(boxes.size() >= 2) context.print("grid: none found; no grid of cells up to " + GRID_LIMIT + " pixels has every sprite inside its own cell");

		String byRows = suggestion(artboard , rows , spacings);
		if(grid != null) context.print("suggest: " + gridSuggestion(artboard , grid));
		if(byRows != null) context.print("suggest by rows: " + byRows);

		String result = "found " + boxes.size() + " sprite" + (boxes.size() == 1 ? "" : "s") + " in " + where;
		if(dropped > 0) result += ", leaving out " + dropped + " piece" + (dropped == 1 ? "" : "s") + " under " + minimum + " pixels";
		return result;

	}

	private static String dump(CliContext context , Invocation invocation) {

		Artboard artboard = context.artboard(invocation.value(0));
		Region region = region(artboard , invocation);
		int[] pixels = read(context , artboard , invocation , region);

		if(invocation.has("-trim")) {

			Region trimmed = trim(pixels , region);
			if(trimmed == null) {

				context.print("dump: " + quote(artboard.name) + " " + region.text() + " has no art");
				return "the region is empty";

			}

			pixels = cut(pixels , region , trimmed);
			region = trimmed;

		}

		if(region.area() > DUMP_LIMIT && !invocation.has("-no-limit")) throw new CliException(
			"the region is " + region.width() + " x " + region.height() + ", " + region.area() + " pixels; -dump prints at most " + DUMP_LIMIT +
			" (128 x 128). Give a smaller -region, -trim, or -no-limit."
		);

		//colors in the order they first appear, transparent left out
		Map<Integer , Integer> order = new HashMap<>();
		List<Integer> colors = new ArrayList<>();
		List<Integer> counts = new ArrayList<>();
		int transparent = 0;
		for(int x : pixels) {

			if(x == 0) {

				transparent++;
				continue;

			}

			Integer index = order.get(x);
			if(index == null) {

				order.put(x , colors.size());
				colors.add(x);
				counts.add(1);

			} else counts.set(index , counts.get(index) + 1);

		}

		int symbolWidth = 1;
		for(long capacity = SYMBOLS.length() ; capacity < colors.size() ; capacity *= SYMBOLS.length()) symbolWidth++;

		String[] symbols = new String[colors.size()];
		for(int i = 0 ; i < symbols.length ; i++) symbols[i] = symbol(i , symbolWidth);
		String clear = ".".repeat(symbolWidth);

		context.print(
			"dump: " + quote(artboard.name) + " " + region.text() + " (X Y W H from the top left), " + colors.size() + " color" + (colors.size() == 1 ? "" : "s") +
			", " + symbolWidth + " character" + (symbolWidth == 1 ? "" : "s") + " per pixel"
		);

		context.print("key: " + clear + " transparent (" + pixels(transparent) + ")");
		for(int i = 0 ; i < symbols.length ; i++) context.print("key: " + symbols[i] + " " + colorText(colors.get(i)) + " (" + pixels(counts.get(i)) + ")");

		int lastY = region.y() + region.height() - 1;
		int labelWidth = String.valueOf(lastY).length();
		String blank = " ".repeat(labelWidth + 1);
		for(String x : ruler(region , symbolWidth)) context.print(blank + x);

		StringBuilder line = new StringBuilder(labelWidth + 1 + region.width() * symbolWidth);
		for(int row = 0 ; row < region.height() ; row++) {

			line.setLength(0);
			String label = String.valueOf(region.y() + row);
			line.append(" ".repeat(labelWidth - label.length())).append(label).append(' ');
			for(int col = 0 ; col < region.width() ; col++) {

				int color = pixels[row * region.width() + col];
				line.append(color == 0 ? clear : symbols[order.get(color)]);

			}

			context.print(line.toString());

		}

		return "printed " + region.width() + " x " + region.height() + " pixels of " + quote(artboard.name) + " at " + region.x() + " " + region.y();

	}

	/*
	 * The -region option, checked against the artboard, or the whole artboard.
	 */
	private static Region region(Artboard artboard , Switches switches) {

		if(!switches.has("-region")) return new Region(0 , 0 , artboard.width() , artboard.height());

		List<String> values = switches.optionValues("-region");
		int x = Switches.integer(values.get(0) , "-region's X" , 0 , artboard.width() - 1);
		int y = Switches.integer(values.get(1) , "-region's Y" , 0 , artboard.height() - 1);
		int width = Switches.integer(values.get(2) , "-region's W" , 1 , 100_000);
		int height = Switches.integer(values.get(3) , "-region's H" , 1 , 100_000);
		if(x + width > artboard.width() || y + height > artboard.height()) throw new CliException(
			"the region " + x + " " + y + " " + width + " " + height + " runs off " + quote(artboard.name) + ", which is " + artboard.width() + " x " +
			artboard.height() + "."
		);

		return new Region(x , y , width , height);

	}

	/*
	 * Reads the region's colors as RGBA, row by row from its top left; 0 is transparent, which includes pixels no layer has and pixels whose
	 * alpha is 0. Colors come from the shown palette, as an export's do.
	 */
	private static int[] read(CliContext context , Artboard artboard , Switches switches , Region region) {

		VisualLayer only = null;
		if(switches.has("-layer")) {

			String name = switches.option("-layer");
			only = LayerCommands.findVisual(artboard , name);
			if(only == null) {

				if(LayerCommands.findNonVisual(artboard , name) != null) throw new CliException(quote(name) + " is a nonvisual layer; only visual layers can be read.");
				throw CliContext.notFound(quote(artboard.name) + " has no visual layer named " + quote(name) , name , LayerCommands.layerNames(artboard , true));

			}

		}

		List<VisualLayer> layers = new ArrayList<>();
		for(Iterator<VisualLayer> x = artboard.visualLayers() ; x.hasNext() ; ) {

			VisualLayer layer = x.next();
			if(!layer.hiding()) layers.add(layer);

		}

		VisualLayer single = only;
		ArtboardPalette palette = context.project().visualPalette().displayed();
		int[] pixels = new int[region.area()];
		context.render(() -> {

			for(int row = 0 ; row < region.height() ; row++) for(int col = 0 ; col < region.width() ; col++) {

				int xIndex = region.x() + col;
				//artboards count rows from the bottom
				int yIndex = artboard.height() - 1 - (region.y() + row);
				LookupPixel lookup;
				if(single != null) lookup = single.get(xIndex , yIndex);
				else lookup = anyLayerHas(layers , xIndex , yIndex) ? artboard.visualCompositeLookupAt(xIndex , yIndex , null) : null;

				if(lookup == null || isBackground(lookup)) continue;
				int rgba = palette.displayRGBA(lookup.unsignedLookupX() , lookup.unsignedLookupY());
				if((rgba & 0xff) != 0) pixels[row * region.width() + col] = rgba;

			}

		});

		return pixels;

	}

	//skips the composite, which makes a background lookup, where no visible layer has a pixel
	private static boolean anyLayerHas(List<VisualLayer> layers , int xIndex , int yIndex) {

		for(VisualLayer x : layers) {

			LayerPixel pixel = x.get(xIndex , yIndex);
			if(pixel != null) return true;

		}

		return false;

	}

	//the two checkered background cells, which no layer's pixel points at
	private static boolean isBackground(LookupPixel lookup) {

		return lookup.unsignedLookupY() == 0 && lookup.unsignedLookupX() <= 1;

	}

	/*
	 * Finds the pieces of art: pixels that aren't transparent and touch, corners included. Boxes are from the artboard's top left.
	 */
	private static List<Box> pieces(int[] pixels , Region region) {

		int width = region.width() , height = region.height();
		boolean[] seen = new boolean[pixels.length];
		int[] stack = new int[64];
		List<Box> boxes = new ArrayList<>();

		for(int start = 0 ; start < pixels.length ; start++) {

			if(pixels[start] == 0 || seen[start]) continue;
			if(boxes.size() == PIECE_LIMIT) throw new CliException(
				"the region has more than " + PIECE_LIMIT + " separate pieces, which doesn't look like sprites. Try a smaller -region or one -layer."
			);

			int left = Integer.MAX_VALUE , top = Integer.MAX_VALUE , right = -1 , bottom = -1 , count = 0;
			int size = 0;
			stack[size++] = start;
			seen[start] = true;
			while(size > 0) {

				int at = stack[--size];
				int x = at % width , y = at / width;
				count++;
				left = Math.min(left , x);
				right = Math.max(right , x);
				top = Math.min(top , y);
				bottom = Math.max(bottom , y);

				for(int dy = -1 ; dy <= 1 ; dy++) for(int dx = -1 ; dx <= 1 ; dx++) {

					int nx = x + dx , ny = y + dy;
					if(nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
					int next = ny * width + nx;
					if(pixels[next] == 0 || seen[next]) continue;
					seen[next] = true;
					if(size == stack.length) stack = Arrays.copyOf(stack , stack.length * 2);
					stack[size++] = next;

				}

			}

			boxes.add(new Box(region.x() + left , region.y() + top , region.x() + right + 1 , region.y() + bottom + 1 , count));

		}

		return boxes;

	}

	/*
	 * Joins boxes that overlap, unless noOverlap, or are at most gap pixels apart, until none are left to join.
	 */
	private static void merge(List<Box> boxes , int gap , boolean noOverlap) {

		boolean joined = true;
		while(joined) {

			joined = false;
			boxes.sort(Comparator.comparingInt(x -> x.left));
			for(int i = 0 ; i < boxes.size() ; i++) {

				Box a = boxes.get(i);
				for(int j = i + 1 ; j < boxes.size() ; j++) {

					Box b = boxes.get(j);
					//sorted by left, so nothing further on can be close enough
					if(b.left - a.right > gap) break;

					int distance = a.distance(b);
					boolean join = distance < 0 ? !noOverlap : gap > 0 && distance <= gap;
					if(!join) continue;

					a.absorb(b);
					boxes.remove(j);
					joined = true;
					j = i;

				}

			}

		}

	}

	/*
	 * Groups boxes into rows: boxes whose vertical spans overlap share a row. Rows go top to bottom, boxes left to right.
	 */
	private static List<Row> rows(List<Box> boxes) {

		List<Box> byTop = new ArrayList<>(boxes);
		byTop.sort(Comparator.comparingInt((Box x) -> x.top).thenComparingInt(x -> x.left));

		List<Row> rows = new ArrayList<>();
		List<Box> current = new ArrayList<>();
		int top = 0 , bottom = 0;
		for(Box x : byTop) {

			if(!current.isEmpty() && x.top >= bottom) {

				rows.add(row(current , top , bottom));
				current = new ArrayList<>();

			}

			if(current.isEmpty()) {

				top = x.top;
				bottom = x.bottom;

			} else bottom = Math.max(bottom , x.bottom);

			current.add(x);

		}

		rows.add(row(current , top , bottom));
		return rows;

	}

	private static Row row(List<Box> boxes , int top , int bottom) {

		boxes.sort(Comparator.comparingInt(x -> x.left));
		return new Row(boxes , top , bottom);

	}

	/*
	 * Finds evenly spaced selectors that each hold one of the row's boxes, trying boxes aligned by their left edges, their right edges and
	 * their middles, or returns null.
	 */
	private static Spacing spacing(Row row , int artboardWidth) {

		List<Box> boxes = row.boxes();
		int widest = 0;
		for(Box x : boxes) widest = Math.max(widest , x.width());

		Box first = boxes.get(0);
		if(boxes.size() == 1) return new Spacing(first.left , first.width() , 0);

		Box second = boxes.get(1);
		int[][] candidates = {
			//left edges
			{first.left , second.left - first.left} ,
			//right edges
			{first.right - widest , second.right - first.right} ,
			//middles, in half pixels
			{Math.floorDiv(first.left + first.right - widest , 2) , ((second.left + second.right) - (first.left + first.right)) / 2}
		};

		for(int[] x : candidates) {

			int start = x[0] , pitch = x[1];
			if(pitch < widest || start < 0) continue;
			Spacing spacing = new Spacing(start , widest , pitch - widest);
			if(fits(boxes , spacing , artboardWidth)) return spacing;

		}

		return null;

	}

	private static boolean fits(List<Box> boxes , Spacing spacing , int artboardWidth) {

		int step = spacing.size() + spacing.gap();
		for(int i = 0 ; i < boxes.size() ; i++) {

			int left = spacing.start() + i * step;
			Box box = boxes.get(i);
			if(box.left < left || box.right > left + spacing.size()) return false;

		}

		return spacing.start() + (boxes.size() - 1) * step + spacing.size() <= artboardWidth;

	}

	/*
	 * A -break-apart for the rows: one rectangular group when every row is spaced alike and the rows are evenly spaced too, otherwise a group
	 * per row. Null if a row isn't evenly spaced.
	 */
	/*
	 * Finds the grid of cells the sheet was likely laid out on: every box inside one cell, no cell holding two, and cells that fit on the
	 * artboard. Each axis is searched alone, then the best of each are paired: the most preferred start (see Axis), then the most cells
	 * occupied, then the smallest cells. Null if no grid fits.
	 */
	private static Grid grid(List<Box> boxes , Artboard artboard) {

		List<Axis> columns = axes(boxes , true , artboard.width());
		List<Axis> rows = axes(boxes , false , artboard.height());

		Grid best = null;
		int bestTier = Integer.MAX_VALUE;
		double bestOccupancy = -1;
		long bestArea = Long.MAX_VALUE;
		for(Axis x : columns) for(Axis y : rows) {

			int tier = Math.max(x.tier() , y.tier());
			if(tier > bestTier) continue;

			Map<Long , Box> cells = new HashMap<>();
			boolean shared = false;
			for(Box box : boxes) {

				long cell = (long) ((box.top - y.start()) / y.size()) * x.count() + (box.left - x.start()) / x.size();
				if(cells.putIfAbsent(cell , box) != null) {

					shared = true;
					break;

				}

			}

			if(shared) continue;

			double occupancy = (double) boxes.size() / ((long) x.count() * y.count());
			long area = (long) x.size() * y.size();
			boolean better = tier < bestTier || occupancy > bestOccupancy || (occupancy == bestOccupancy && area < bestArea);
			if(!better) continue;

			best = new Grid(x , y , cells);
			bestTier = tier;
			bestOccupancy = occupancy;
			bestArea = area;

		}

		return best;

	}

	/*
	 * The sizes and starts of cells along one axis that put every box inside one cell, most preferred first. For a size, a box allows the
	 * starts, counted modulo the size, that keep it off a cell's edge, a run of size - box size + 1 of them; the starts every box allows
	 * are counted with a difference array, so each size costs the number of boxes plus the size.
	 */
	private static List<Axis> axes(List<Box> boxes , boolean horizontal , int limit) {

		int largest = 0 , firstStart = Integer.MAX_VALUE , lastEnd = 0;
		for(Box x : boxes) {

			int start = horizontal ? x.left : x.top , end = horizontal ? x.right : x.bottom;
			largest = Math.max(largest , end - start);
			firstStart = Math.min(firstStart , start);
			lastEnd = Math.max(lastEnd , end);

		}

		List<Axis> found = new ArrayList<>();
		int biggest = Math.min(GRID_LIMIT , limit);
		int[] allowed = new int[biggest + 1];
		for(int size = Math.max(1 , largest) ; size <= biggest ; size++) {

			Arrays.fill(allowed , 0 , size + 1 , 0);
			for(Box x : boxes) {

				int start = horizontal ? x.left : x.top , end = horizontal ? x.right : x.bottom;
				int run = size - (end - start) + 1;
				int from = Math.floorMod(start - (run - 1) , size);
				allowed[from]++;
				if(from + run <= size) allowed[from + run]--;
				else {

					allowed[size]--;
					allowed[0]++;
					allowed[from + run - size]--;

				}

			}

			int sum = 0;
			for(int start = 0 ; start < size ; start++) {

				sum += allowed[start];
				//cells start at the grid's start, so no box may begin before it
				if(sum != boxes.size() || start > firstStart) continue;
				int count = Math.ceilDiv(lastEnd - start , size);
				if(start + count * size > limit) continue;
				int tier = start != 0 ? 2 : limit % size == 0 ? 0 : 1;
				found.add(new Axis(start , size , count , tier));

			}

		}

		found.sort(Comparator.comparingInt(Axis::tier).thenComparingInt(Axis::size).thenComparingInt(Axis::start));
		return found.size() > AXIS_CANDIDATES ? found.subList(0 , AXIS_CANDIDATES) : found;

	}

	private static void printGrid(CliContext context , Grid grid) {

		Axis columns = grid.columns() , rows = grid.rows();
		int cells = columns.count() * rows.count();
		context.print(
			"grid: " + columns.size() + " x " + rows.size() + " from " + columns.start() + " " + rows.start() + ", " + columns.count() + " x " +
			rows.count() + " cells, " + grid.cells().size() + " of " + cells + " hold a sprite; every sprite is inside its own cell"
		);

		StringBuilder line = new StringBuilder();
		StringBuilder sprites = new StringBuilder();
		for(int row = 0 ; row < rows.count() ; row++) {

			line.setLength(0);
			sprites.setLength(0);
			for(int column = 0 ; column < columns.count() ; column++) {

				Box box = grid.at(row , column);
				if(box == null) continue;
				line.append(' ').append(column);
				sprites.append(' ').append(box.number);

			}

			if(line.isEmpty()) context.print("  grid row " + row + ": empty");
			else context.print("  grid row " + row + ": columns" + line + " (sprites" + sprites + ")");

		}

	}

	/*
	 * A -break-apart cutting every cell of the grid as one rectangular group, leaving out the empty cells by name, or with -skip-empty if
	 * there are many.
	 */
	private static String gridSuggestion(Artboard artboard , Grid grid) {

		Axis columns = grid.columns() , rows = grid.rows();
		int cells = columns.count() * rows.count();
		int empty = cells - grid.cells().size();

		StringBuilder command = new StringBuilder("-break-apart ").append(quote(artboard.name));
		if(empty > REMOVE_CELL_LIMIT) command.append(" -skip-empty");
		command.append(" -group -count ").append(cells).append(" -size ").append(columns.size()).append(' ').append(rows.size());
		command.append(" -columns ").append(columns.count()).append(" -line-gap 0 -offset ").append(columns.start()).append(' ').append(rows.start());
		if(empty > 0 && empty <= REMOVE_CELL_LIMIT) for(int row = 0 ; row < rows.count() ; row++) for(int column = 0 ; column < columns.count() ; column++) {

			if(grid.at(row , column) == null) command.append(" -remove-cell ").append(row).append(' ').append(column);

		}

		return command.toString();

	}

	private static String suggestion(Artboard artboard , List<Row> rows , List<Spacing> spacings) {

		for(Spacing x : spacings) if(x == null) return null;

		String command = "-break-apart " + quote(artboard.name);
		String whole = oneGroup(artboard , rows , spacings);
		if(whole != null) return command + " " + whole;

		StringBuilder groups = new StringBuilder(command);
		for(int i = 0 ; i < rows.size() ; i++) {

			Row row = rows.get(i);
			Spacing spacing = spacings.get(i);
			int count = row.boxes().size();
			groups.append(" -group -count ").append(count).append(" -size ").append(spacing.size()).append(' ').append(row.height());
			if(spacing.gap() > 0) groups.append(" -gap ").append(spacing.gap());
			groups.append(" -columns ").append(count).append(" -offset ").append(spacing.start()).append(' ').append(row.top());

		}

		return groups.toString();

	}

	private static String oneGroup(Artboard artboard , List<Row> rows , List<Spacing> spacings) {

		Spacing first = spacings.get(0);
		int columns = rows.get(0).boxes().size();
		int total = 0 , tallest = 0;
		for(int i = 0 ; i < rows.size() ; i++) {

			Spacing x = spacings.get(i);
			int count = rows.get(i).boxes().size();
			//every row but the last is full, and the last may stop early
			boolean countFits = i < rows.size() - 1 ? count == columns : count <= columns;
			if(x.start() != first.start() || x.size() != first.size() || (count > 1 && x.gap() != first.gap()) || !countFits) return null;
			total += count;
			tallest = Math.max(tallest , rows.get(i).height());

		}

		int top = rows.get(0).top();
		int pitch = rows.size() > 1 ? rows.get(1).top() - top : tallest;
		if(pitch < tallest) return null;
		for(int i = 0 ; i < rows.size() ; i++) {

			int rowTop = top + i * pitch;
			for(Box x : rows.get(i).boxes()) if(x.top < rowTop || x.bottom > rowTop + tallest) return null;

		}

		if(top + (rows.size() - 1) * pitch + tallest > artboard.height()) return null;

		StringBuilder group = new StringBuilder("-group -count ").append(total).append(" -size ").append(first.size()).append(' ').append(tallest);
		if(first.gap() > 0) group.append(" -gap ").append(first.gap());
		if(rows.size() > 1) group.append(" -line-gap ").append(pitch - tallest);
		group.append(" -columns ").append(columns).append(" -offset ").append(first.start()).append(' ').append(top);
		return group.toString();

	}

	/*
	 * The box around the region's art, or null if it has none.
	 */
	private static Region trim(int[] pixels , Region region) {

		int left = Integer.MAX_VALUE , top = Integer.MAX_VALUE , right = -1 , bottom = -1;
		for(int row = 0 ; row < region.height() ; row++) for(int col = 0 ; col < region.width() ; col++) {

			if(pixels[row * region.width() + col] == 0) continue;
			left = Math.min(left , col);
			right = Math.max(right , col);
			top = Math.min(top , row);
			bottom = Math.max(bottom , row);

		}

		if(right < 0) return null;
		return new Region(region.x() + left , region.y() + top , right - left + 1 , bottom - top + 1);

	}

	private static int[] cut(int[] pixels , Region from , Region to) {

		int[] cut = new int[to.area()];
		for(int row = 0 ; row < to.height() ; row++) System.arraycopy(
			pixels , (to.y() - from.y() + row) * from.width() + (to.x() - from.x()) ,
			cut , row * to.width() ,
			to.width()
		);

		return cut;

	}

	/*
	 * Lines of column numbers over the rows: the ones digit of every column, and above it the tens, hundreds and so on at every tenth.
	 */
	private static List<String> ruler(Region region , int symbolWidth) {

		int last = region.x() + region.width() - 1;
		int places = String.valueOf(last).length();
		List<String> lines = new ArrayList<>();
		for(int place = places - 1 ; place >= 0 ; place--) {

			int divisor = (int) Math.pow(10 , place);
			StringBuilder line = new StringBuilder(region.width() * symbolWidth);
			for(int col = region.x() ; col <= last ; col++) {

				boolean shown = place == 0 || (col % 10 == 0 && col >= divisor) || (col == region.x() && col >= divisor);
				line.append(shown ? (char) ('0' + col / divisor % 10) : ' ');
				line.append(" ".repeat(symbolWidth - 1));

			}

			lines.add(line.toString().stripTrailing());

		}

		return lines;

	}

	private static String symbol(int index , int width) {

		char[] symbol = new char[width];
		for(int i = width - 1 ; i >= 0 ; i--) {

			symbol[i] = SYMBOLS.charAt(index % SYMBOLS.length());
			index /= SYMBOLS.length();

		}

		return new String(symbol);

	}

	private static String pixels(int count) {

		return count + (count == 1 ? " pixel" : " pixels");

	}

	private static String colorText(int rgba) {

		return String.format("#%08X" , rgba);

	}

}
