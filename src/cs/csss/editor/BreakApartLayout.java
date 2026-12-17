package cs.csss.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

import cs.csss.project.Artboard;

/**
 * Lays out the selectors of the break apart tool, which cuts an artboard such as an imported sprite sheet into many artboards.
 * <p>
 * 	Selectors are made by a list of {@link Group groups}. Every selector of a group has the group's size and is placed to the right of
 * 	the previous one, separated by the group's horizontal gap. A selector that would cross the right edge of the source is fed onto a
 * 	new line instead, starting below the lowest selector of the current line, separated by the vertical gap, and lined up with the start
 * 	of the line above. A group's {@link StartMode start mode} gives only its starting place: the top left of the source, right after the
 * 	previous group, beside it, or on a new row. Every group's offset then moves all of its selectors from there, in pixels or in steps of a
 * 	selector and its gap.
 * </p>
 * <p>
 * 	A {@link Group#rectangular rectangular} group feeds a line after a chosen number of columns instead of at the right edge, and every one of
 * 	its lines starts where its first line started, so its selectors form a rectangle. One that crosses the edge is invalid rather than fed
 * 	early, which would change the rectangle's shape. {@link StartMode#BESIDE_PREVIOUS Beside Previous} groups start on the top row of the group
 * 	before them, forming a set of groups side by side. A {@link StartMode#NEW_ROW New Row} group goes right below the group that started the
 * 	previous row if that group is rectangular, so art under it beside taller groups can be reached, and below all of the previous row
 * 	otherwise. Selectors that then overlap an earlier group's can be found with {@link #overlapsEarlierGroup(List)}.
 * </p>
 * <p>
 * 	Positions in this class are in pixels from the <em>top left</em> of the source, with y increasing downward, which is how sprite
 * 	sheets are usually measured. Artboards index pixels from the bottom left, so {@link Selector#bottomY(int)} converts.
 * </p>
 */
public final class BreakApartLayout {

	/**
	 * Where a group places its first selector.
	 */
	public enum StartMode {

		/**
		 * At the top left of the source, moved by the group's offset. Lines fed by this group, and later new rows, start at its left.
		 */
		OFFSET("At Offset") ,
		/**
		 * On the same line as the last selector of the previous group, after the group's horizontal gap.
		 */
		AFTER_PREVIOUS("After Previous") ,
		/**
		 * On the top row of the previous group, to the right of its widest row, after the group's horizontal gap. Lines fed by this group start
		 * where it started, so it extends downward beside the previous group.
		 */
		BESIDE_PREVIOUS("Beside Previous") ,
		/**
		 * At the start of a new row. If the group that started the previous row is {@link Group#rectangular rectangular}, the new row starts
		 * right below that group, even if groups beside it reach further down. Otherwise it starts below everything on the previous row.
		 */
		NEW_ROW("New Row");

		/**
		 * Name of this mode for the UI.
		 */
		public final String text;

		StartMode(String text) {

			this.text = text;

		}

	}

	/**
	 * What a group's new artboards are collected into. A group has at most one, because artboards shouldn't make up both animations and tile
	 * sets.
	 */
	public enum Destination {

		/**
		 * The new artboards are left loose.
		 */
		NONE ,
		/**
		 * The new artboards are put into a new animation.
		 */
		ANIMATION ,
		/**
		 * The new artboards are added to a tile set that already exists.
		 */
		ADD_TO_TILE_SET ,
		/**
		 * The new artboards are added to a new tile set.
		 */
		CREATE_TILE_SET;

	}

	/**
	 * A run of selectors that share a size. Fields are edited directly by the break apart menu.
	 */
	public static final class Group {

		/**
		 * Number of selectors in this group.
		 */
		public int count = 1;

		/**
		 * Size of each selector of this group.
		 */
		public int width = 16 , height = 16;

		/**
		 * Distance between selectors on a line.
		 */
		public int horizontalGap = 0;

		/**
		 * Whether this group feeds a line after {@link #columns} selectors, with every line starting where its first line started, instead of
		 * feeding at the right edge of the source.
		 */
		public boolean rectangular = false;

		/**
		 * Number of selectors on each line of a {@link #rectangular} group. The last line has fewer if {@link #count} doesn't fill it.
		 */
		public int columns = 1;

		/**
		 * Distance from the bottom of one line to the top of the next. Only used when {@link #autoVerticalGap} is {@code false}.
		 */
		public int verticalGap = 0;

		/**
		 * When {@code true}, the vertical gap is the vertical gap of the previous group, or 0 for the first group.
		 */
		public boolean autoVerticalGap = true;

		/**
		 * How this group places its first selector.
		 */
		public StartMode start = StartMode.OFFSET;

		/**
		 * How far the group is moved from the place its {@link #start} mode gives, which for {@link StartMode#OFFSET OFFSET} is the top left
		 * of the source. In pixels, or in steps of a selector and its gap when {@link #offsetInSizes} is {@code true}. Can be negative.
		 */
		public int x = 0 , y = 0;

		/**
		 * Whether {@link #x} counts steps of width plus horizontal gap and {@link #y} steps of height plus vertical gap, instead of pixels.
		 */
		public boolean offsetInSizes = false;

		/**
		 * Whether the break apart brush edits this group. At most one group of a menu has it; the group's {@link #added} and {@link #removed}
		 * cells apply whether it is set or not.
		 */
		public boolean selectByBrush = false;

		/**
		 * Cells of this group's {@link #gridX grid} the brush added selectors in, beyond those the group's settings make.
		 */
		public final TreeSet<Cell> added = new TreeSet<>();

		/**
		 * Cells of this group's grid whose selectors, made by the group's settings, the brush removed.
		 */
		public final TreeSet<Cell> removed = new TreeSet<>();

		/**
		 * The group's grid, set by {@link BreakApartLayout#compute(int, int, List) compute}: the top left of its first selector, and steps of
		 * width plus horizontal gap and height plus vertical gap. Cell (0, 0) is the first selector. Read by the brush to turn clicks into cells.
		 */
		public int gridX , gridTop , gridStepX = 1 , gridStepY = 1;

		/**
		 * What the artboards made by this group are collected into.
		 */
		public Destination destination = Destination.NONE;

		/**
		 * Returns a copy of this group.
		 *
		 * @return Copy of this group.
		 */
		public Group copy() {

			Group copy = new Group();
			copy.count = count;
			copy.width = width;
			copy.height = height;
			copy.horizontalGap = horizontalGap;
			copy.rectangular = rectangular;
			copy.columns = columns;
			copy.verticalGap = verticalGap;
			copy.autoVerticalGap = autoVerticalGap;
			copy.start = start;
			copy.x = x;
			copy.y = y;
			copy.offsetInSizes = offsetInSizes;
			//only one group is edited by the brush at a time, so a copy isn't
			copy.added.addAll(added);
			copy.removed.addAll(removed);
			copy.gridX = gridX;
			copy.gridTop = gridTop;
			copy.gridStepX = gridStepX;
			copy.gridStepY = gridStepY;
			copy.destination = destination;
			return copy;

		}

		/**
		 * Returns the row of this group's grid that holds a pixel of the source, using the grid {@code compute} last found.
		 *
		 * @param topY pixels from the top of the source
		 * @return The row, negative above the first selector.
		 */
		public int rowAt(int topY) {

			return Math.floorDiv(topY - gridTop , Math.max(1 , gridStepY));

		}

		/**
		 * Returns the column of this group's grid that holds a pixel of the source, using the grid {@code compute} last found.
		 *
		 * @param x pixels from the left of the source
		 * @return The column, negative left of the first selector.
		 */
		public int columnAt(int x) {

			return Math.floorDiv(x - gridX , Math.max(1 , gridStepX));

		}

		/**
		 * Returns whether the brush has changed this group.
		 *
		 * @return {@code true} if the brush added or removed any of this group's selectors.
		 */
		public boolean brushEdited() {

			return !added.isEmpty() || !removed.isEmpty();

		}

		/**
		 * Returns the horizontal offset in pixels.
		 *
		 * @return {@link #x} in pixels.
		 */
		public int offsetPixelsX() {

			return offsetInSizes ? x * stepX() : x;

		}

		/**
		 * Returns the vertical offset in pixels.
		 *
		 * @param verticalGap the vertical gap this group uses, which may be inherited (see
		 * 	{@link BreakApartLayout#effectiveVerticalGap(List, int) effectiveVerticalGap})
		 * @return {@link #y} in pixels.
		 */
		public int offsetPixelsY(int verticalGap) {

			return offsetInSizes ? y * stepY(verticalGap) : y;

		}

		/**
		 * Switches the units of the offset, converting {@link #x} and {@link #y} so the group stays where it is. Pixels that aren't a whole
		 * number of steps round to the nearest step.
		 *
		 * @param inSizes {@code true} to count steps of a selector and its gap, {@code false} to count pixels
		 * @param verticalGap the vertical gap this group uses, which may be inherited
		 */
		public void offsetInSizes(boolean inSizes , int verticalGap) {

			if(inSizes == offsetInSizes) return;

			if(inSizes) {

				x = (int) Math.round((double) x / stepX());
				y = (int) Math.round((double) y / stepY(verticalGap));

			} else {

				x *= stepX();
				y *= stepY(verticalGap);

			}

			offsetInSizes = inSizes;

		}

		//at least 1, so a group with no size still has a step to divide by
		private int stepX() {

			return Math.max(1 , width + Math.max(0 , horizontalGap));

		}

		private int stepY(int verticalGap) {

			return Math.max(1 , height + Math.max(0 , verticalGap));

		}

	}

	/**
	 * A cell of a brush group's grid. Cells sort in reading order: by row, then by column.
	 *
	 * @param row cells down from the grid's first row
	 * @param column cells right from the grid's first column
	 */
	public record Cell(int row , int column) implements Comparable<Cell> {

		@Override public int compareTo(Cell other) {

			return row != other.row ? Integer.compare(row , other.row) : Integer.compare(column , other.column);

		}

	}

	/**
	 * One region of the source that becomes a new artboard.
	 *
	 * @param x pixels from the left of the source to the left of this selector
	 * @param topY pixels from the top of the source to the top of this selector
	 * @param width width of this selector
	 * @param height height of this selector
	 * @param valid whether this selector lies entirely on the source
	 * @param group index of the group that made this selector
	 */
	public record Selector(int x , int topY , int width , int height , boolean valid , int group) {

		/**
		 * Returns the bottom y pixel index of this selector in an artboard of the given height, whose pixels are indexed from the bottom.
		 *
		 * @param sourceHeight height of the source artboard
		 * @return Bottom y index of this selector.
		 */
		public int bottomY(int sourceHeight) {

			return sourceHeight - topY - height;

		}

	}

	/**
	 * What the break apart menu currently shows, rendered over the source artboard. Instances are never modified, so the render thread can
	 * read one while the UI makes the next.
	 *
	 * @param source the artboard being broken apart
	 * @param selectors the selectors of the current settings
	 * @param skipEmpty whether empty selectors will be skipped
	 */
	public record Preview(Artboard source , List<Selector> selectors , boolean skipEmpty) {

		/**
		 * Creates a preview, keeping an unmodifiable copy of {@code selectors}.
		 */
		public Preview {

			selectors = List.copyOf(selectors);

		}

	}

	private BreakApartLayout() {}

	/**
	 * Computes the selectors made by {@code groups} over a source of the given size. Groups with a count, width or height below 1 make
	 * no selectors, and negative gaps are treated as 0. Offsets can be negative; selectors moved off the source are invalid. The first group
	 * always starts at the top left of the source, moved by its offset.
	 *
	 * @param sourceWidth width of the source artboard
	 * @param sourceHeight height of the source artboard
	 * @param groups the groups, in order
	 * @return The selectors, group by group, and within a group in the order they are placed.
	 */
	public static List<Selector> compute(int sourceWidth , int sourceHeight , List<Group> groups) {

		if(groups.isEmpty()) return Collections.emptyList();

		List<Selector> selectors = new ArrayList<>();

		int lineStartX = 0 , cursorX = 0 , lineTop = 0 , lineBottom = 0 , verticalGap = 0;
		//the top row and the right of the widest row of the last group that made selectors
		int previousTop = 0 , previousRight = 0;
		//the group that started the current row, and the bottom of its selectors
		int rowFirstGroup = -1 , rowFirstBottom = 0;
		boolean rowFirstRectangular = false;
		boolean first = true;
		//the right of the last selector the settings placed, which brush edits don't change so later groups don't move while brushing
		int lastRight = 0;
		boolean placedAny = false;

		for(int groupIndex = 0 ; groupIndex < groups.size() ; groupIndex++) {

			Group group = groups.get(groupIndex);

			int horizontalGap = Math.max(0 , group.horizontalGap);
			StartMode start = first ? StartMode.OFFSET : group.start;

			//an auto gap keeps the previous group's gap, and the y offset only moves the group, so it never spaces lines
			if(!group.autoVerticalGap) verticalGap = Math.max(0 , group.verticalGap);

			switch(start) {

				case OFFSET -> {

					lineStartX = cursorX = 0;
					lineTop = lineBottom = 0;

				}

				//cursorX includes the previous group's gap, so measure from the previous selector with this group's gap instead
				case AFTER_PREVIOUS -> {

					if(placedAny) cursorX = lastRight + horizontalGap;

				}

				//lineBottom is kept, so whatever comes after this set of groups goes below all of it
				case BESIDE_PREVIOUS -> {

					if(placedAny) {

						cursorX = previousRight + horizontalGap;
						lineTop = previousTop;

					}

				}

				//right below a rectangle that started the row leaves the space under it beside taller groups reachable
				case NEW_ROW -> {

					int above = rowFirstRectangular ? rowFirstBottom : lineBottom;
					lineTop = lineBottom = above + verticalGap;
					cursorX = lineStartX;

				}

			}

			first = false;

			//the start mode only gives the starting place; the offset moves every selector of the group from there
			int offsetX = group.offsetPixelsX() , offsetY = group.offsetPixelsY(verticalGap);
			int lineFeedX = lineStartX + offsetX;
			cursorX += offsetX;
			lineTop += offsetY;

			//a group that starts a row sets where later rows start, so they line up under where it actually is
			if(start == StartMode.OFFSET || start == StartMode.NEW_ROW) {

				lineStartX = cursorX;
				lineBottom = lineTop;
				rowFirstGroup = groupIndex;
				rowFirstRectangular = group.rectangular;
				rowFirstBottom = lineTop;

			}

			//the grid brush edits use; moved to the first selector once there is one
			int groupStart = selectors.size();
			group.gridX = cursorX;
			group.gridTop = lineTop;
			group.gridStepX = Math.max(1 , group.width + horizontalGap);
			group.gridStepY = Math.max(1 , group.height + verticalGap);

			if(group.width < 1 || group.height < 1) continue;

			//these groups feed under their own rows, not under the set of groups around them, whose bottom lineBottom keeps
			boolean ownLeft = group.rectangular || start == StartMode.BESIDE_PREVIOUS;
			int rowStartX = ownLeft ? cursorX : lineFeedX;
			int columns = Math.max(1 , group.columns);

			for(int i = 0 ; i < group.count ; i++) {

				//a line feed at the edge is skipped at the start of a line, where feeding would never make room
				boolean feed = group.rectangular ? i > 0 && i % columns == 0 : cursorX + group.width > sourceWidth && cursorX != rowStartX;

				if(feed) {

					if(ownLeft) lineTop += group.height + verticalGap;
					else lineTop = lineBottom = lineBottom + verticalGap;

					cursorX = rowStartX;

				}

				boolean valid = cursorX >= 0 && lineTop >= 0 && cursorX + group.width <= sourceWidth && lineTop + group.height <= sourceHeight;
				selectors.add(new Selector(cursorX , lineTop , group.width , group.height , valid , groupIndex));

				//measured here because a group's first selector can itself be fed onto a new line
				if(i == 0) {

					previousTop = lineTop;
					previousRight = 0;
					group.gridX = cursorX;
					group.gridTop = lineTop;

				}

				lineBottom = Math.max(lineBottom , lineTop + group.height);
				if(groupIndex == rowFirstGroup) rowFirstBottom = Math.max(rowFirstBottom , lineTop + group.height);
				previousRight = Math.max(previousRight , cursorX + group.width);
				lastRight = cursorX + group.width;
				placedAny = true;
				cursorX += group.width + horizontalGap;

			}

			if(group.brushEdited()) applyBrushEdits(selectors , groupStart , group , groupIndex , sourceWidth , sourceHeight);

		}

		return selectors;

	}

	/**
	 * Replaces the selectors the settings made for a group, from {@code groupStart} to the end of {@code selectors}, with the ones left after the
	 * brush's removals plus the ones it added, in reading order.
	 */
	private static void applyBrushEdits(List<Selector> selectors , int groupStart , Group group , int groupIndex , int sourceWidth , int sourceHeight) {

		List<Selector> made = selectors.subList(groupStart , selectors.size());
		List<Selector> edited = new ArrayList<>(made.size() + group.added.size());
		TreeSet<Cell> taken = new TreeSet<>();

		for(Selector x : made) {

			Cell cell = new Cell(group.rowAt(x.topY()) , group.columnAt(x.x()));
			if(group.removed.contains(cell)) continue;
			edited.add(x);
			taken.add(cell);

		}

		for(Cell cell : group.added) {

			//a cell the settings now fill doesn't get a second selector
			if(taken.contains(cell)) continue;

			int x = group.gridX + cell.column() * group.gridStepX , top = group.gridTop + cell.row() * group.gridStepY;
			boolean valid = x >= 0 && top >= 0 && x + group.width <= sourceWidth && top + group.height <= sourceHeight;
			edited.add(new Selector(x , top , group.width , group.height , valid , groupIndex));

		}

		edited.sort((a , b) -> a.topY() != b.topY() ? Integer.compare(a.topY() , b.topY()) : Integer.compare(a.x() , b.x()));
		made.clear();
		selectors.addAll(edited);

	}

	/**
	 * Returns whether a selector of the group at {@code groupIndex} sits in a cell of its grid.
	 *
	 * @param selectors selectors {@link #compute(int, int, List) compute} returned
	 * @param group the group
	 * @param groupIndex index of the group
	 * @param row a row of the group's grid
	 * @param column a column of the group's grid
	 * @return {@code true} if one of the group's selectors is in that cell.
	 */
	public static boolean hasSelectorIn(List<Selector> selectors , Group group , int groupIndex , int row , int column) {

		for(int i = 0 , size = selectors.size() ; i < size ; i++) {

			Selector x = selectors.get(i);
			if(x.group() == groupIndex && group.rowAt(x.topY()) == row && group.columnAt(x.x()) == column) return true;

		}

		return false;

	}

	/**
	 * Returns the vertical gap the group at {@code index} uses, following the same rule as {@link #compute(int, int, List) compute}: a group
	 * with an automatic gap keeps the gap of the group before it, and the first group's is 0.
	 *
	 * @param groups the groups, in order
	 * @param index index of a group in {@code groups}
	 * @return The group's vertical gap.
	 */
	public static int effectiveVerticalGap(List<Group> groups , int index) {

		int gap = 0;
		for(int i = 0 ; i <= index ; i++) if(!groups.get(i).autoVerticalGap) gap = Math.max(0 , groups.get(i).verticalGap);
		return gap;

	}

	/**
	 * Finds the selectors that overlap a selector of an earlier group that is kept. Selectors are checked in order, so one that overlaps only
	 * selectors that are themselves dropped is kept. Selectors that only touch don't overlap.
	 *
	 * @param selectors selectors in the order {@link #compute(int, int, List) compute} returns them, which is group by group
	 * @return For each selector, {@code true} if it overlaps a kept selector of an earlier group.
	 */
	public static boolean[] overlapsEarlierGroup(List<Selector> selectors) {

		boolean[] overlaps = new boolean[selectors.size()];

		for(int i = 0 ; i < overlaps.length ; i++) {

			Selector later = selectors.get(i);

			//the selectors of earlier groups all come before the first selector of this group
			for(int j = 0 ; j < i && selectors.get(j).group() < later.group() ; j++) {

				if(overlaps[j]) continue;

				Selector earlier = selectors.get(j);
				if(
					later.x() < rightOf(earlier) && earlier.x() < rightOf(later) &&
					later.topY() < earlier.topY() + earlier.height() && earlier.topY() < later.topY() + later.height()
				) {

					overlaps[i] = true;
					break;

				}

			}

		}

		return overlaps;

	}

	private static int rightOf(Selector selector) {

		return selector.x() + selector.width();

	}

}
