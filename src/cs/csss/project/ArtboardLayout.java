package cs.csss.project;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Works out where the animations and loose artboards of a project go. It is plain arithmetic over sizes, so it needs no OpenGL and can be
 * checked on its own.
 *
 * <p>
 * 	x grows to the right and y grows upward. Every row is left aligned at x = 0, and the top edge of the top row is at y = 0; the rows after it
 * 	go downward.
 * </p>
 *
 * <p>
 * 	The top row decides the width {@code T} that no other row may pass. It is the longest animation, or a single loose artboard wider than every
 * 	animation (unless {@link Settings#bigArtboardBelow} puts that artboard under the last animation row instead), followed by the animations and
 * 	loose artboards flagged to be appended to it. Under it, rows are filled by best fit: the widest animation left starts a row, then the widest animation that
 * 	still fits is added until none does. Leftover width is given to loose artboards when {@link Settings#mixLoose} is on. Whatever remains is
 * 	shelf packed below, tallest first.
 * </p>
 */
public final class ArtboardLayout {

	/**
	 * Spacing and behavior of the layout.
	 *
	 * @param horizontalGap space between animations in a row
	 * @param looseHorizontalGap space before a loose artboard in a row
	 * @param verticalGap space between rows
	 * @param mixLoose whether loose artboards may share rows with animations
	 * @param bigArtboardBelow whether an artboard wider than every animation goes under the last animation row instead of being the top row
	 */
	public record Settings(int horizontalGap , int looseHorizontalGap , int verticalGap , boolean mixLoose , boolean bigArtboardBelow) {

		/**
		 * The settings used until the user changes them.
		 */
		public static final Settings DEFAULT = new Settings(25 , 16 , 25 , true , false);

	}

	/**
	 * Something to place: an animation (all of its frames side by side, with no gap between them) or a loose artboard.
	 *
	 * @param width the width, the sum of the frame widths for an animation
	 * @param height the height, that of the tallest frame for an animation
	 * @param animation whether this is an animation
	 * @param appendToTopRow whether this goes after the top row
	 */
	public record Item(int width , int height , boolean animation , boolean appendToTopRow) {}

	/**
	 * The position of every item, by index in the list given to {@link #arrange}.
	 *
	 * @param left left edge of each item
	 * @param top top edge of each item
	 */
	public record Result(int[] left , int[] top) {}

	private static volatile Settings current = Settings.DEFAULT;

	private ArtboardLayout() {}

	/**
	 * Returns the settings that {@link CSSSProject#arrangeArtboards()} uses. They belong to the user, not to a project.
	 *
	 * @return The current layout settings.
	 */
	public static Settings settings() {

		return current;

	}

	/**
	 * Sets the settings that {@link CSSSProject#arrangeArtboards()} uses. Gaps below 0 are raised to 0.
	 *
	 * @param settings new settings
	 */
	public static void settings(Settings settings) {

		current = new Settings(
			Math.max(0 , settings.horizontalGap()) ,
			Math.max(0 , settings.looseHorizontalGap()) ,
			Math.max(0 , settings.verticalGap()) ,
			settings.mixLoose() ,
			settings.bigArtboardBelow()
		);

	}

	/**
	 * Places {@code items}. Animations with no width are left at (0, 0).
	 *
	 * @param items what to place
	 * @param settings spacing and behavior
	 * @return Position of each item.
	 */
	public static Result arrange(List<Item> items , Settings settings) {

		int n = items.size();
		int[] left = new int[n] , top = new int[n];

		List<Integer> animations = new ArrayList<>() , loose = new ArrayList<>();
		for(int i = 0 ; i < n ; i++) {

			Item x = items.get(i);
			if(x.animation()) {

				if(x.width() > 0) animations.add(i);

			} else loose.add(i);

		}

		//widest first; List.sort is stable so equal items keep their order
		Comparator<Integer> byWidth = (a , b) -> items.get(b).width() - items.get(a).width();
		Comparator<Integer> byHeight = (a , b) -> items.get(b).height() - items.get(a).height();
		animations.sort(byWidth);
		loose.sort(byHeight);

		int longest = animations.isEmpty() ? 0 : items.get(animations.get(0)).width();

		//the widest loose artboard, if it is wider than every animation
		int big = -1;
		for(int i : loose) if(items.get(i).width() > longest && (big == -1 || items.get(i).width() > items.get(big).width())) big = i;

		int rowTop = 0;
		int width;
		boolean placedBig = false;

		List<Integer> remainingAnimations = new ArrayList<>(animations);
		List<Integer> remainingLoose = new ArrayList<>(loose);

		int primary = -1;
		if(big != -1 && !settings.bigArtboardBelow()) {

			primary = big;
			remainingLoose.remove((Integer) big);
			placedBig = true;

		} else if(!animations.isEmpty()) {

			primary = remainingAnimations.remove(0);

		}

		if(primary != -1) {

			//the top row: its first item, then the artboards flagged to follow it
			int x = 0 , rowHeight = items.get(primary).height();
			left[primary] = 0;
			top[primary] = rowTop;
			x = items.get(primary).width();

			//flagged animations first, widest first, then flagged loose artboards
			for(int i = 0 ; i < remainingAnimations.size() ; ) {

				int index = remainingAnimations.get(i);
				Item item = items.get(index);
				if(!item.appendToTopRow()) {

					i++;
					continue;

				}

				remainingAnimations.remove(i);
				left[index] = x + settings.horizontalGap();
				top[index] = rowTop;
				x = left[index] + item.width();
				rowHeight = Math.max(rowHeight , item.height());

			}

			for(int i = 0 ; i < remainingLoose.size() ; ) {

				Item item = items.get(remainingLoose.get(i));
				if(!item.appendToTopRow() || (big != -1 && remainingLoose.get(i) == big)) {

					i++;
					continue;

				}

				int index = remainingLoose.remove(i);
				left[index] = x + settings.looseHorizontalGap();
				top[index] = rowTop;
				x = left[index] + item.width();
				rowHeight = Math.max(rowHeight , item.height());

			}

			width = x;
			rowTop -= rowHeight + settings.verticalGap();

		} else {

			//nothing to anchor the width to: a roughly square block, never narrower than the widest artboard
			long area = 0;
			int widest = 0;
			for(int i : loose) {

				Item item = items.get(i);
				area += (long) (item.width() + settings.looseHorizontalGap()) * (item.height() + settings.verticalGap());
				widest = Math.max(widest , item.width());

			}

			width = Math.max(widest , (int) Math.ceil(Math.sqrt(area)));

		}

		//rows of animations, then loose artboards that fit in what they leave
		while(!remainingAnimations.isEmpty()) {

			int first = remainingAnimations.remove(0);
			left[first] = 0;
			top[first] = rowTop;
			int x = items.get(first).width() , rowHeight = items.get(first).height();

			for(int i = 0 ; i < remainingAnimations.size() ; ) {

				int index = remainingAnimations.get(i);
				Item item = items.get(index);
				if(x + settings.horizontalGap() + item.width() > width) {

					i++;
					continue;

				}

				remainingAnimations.remove(i);
				left[index] = x + settings.horizontalGap();
				top[index] = rowTop;
				x = left[index] + item.width();
				rowHeight = Math.max(rowHeight , item.height());

			}

			if(settings.mixLoose()) {

				//not taller than the row, so they cost no vertical space
				for(int i = 0 ; i < remainingLoose.size() ; ) {

					int index = remainingLoose.get(i);
					Item item = items.get(index);
					if(item.height() > rowHeight || x + settings.looseHorizontalGap() + item.width() > width) {

						i++;
						continue;

					}

					remainingLoose.remove(i);
					left[index] = x + settings.looseHorizontalGap();
					top[index] = rowTop;
					x = left[index] + item.width();

				}

			}

			rowTop -= rowHeight + settings.verticalGap();

		}

		//a wide artboard held back from the top goes under the last row that has an animation
		if(big != -1 && !placedBig) {

			left[big] = 0;
			top[big] = rowTop;
			remainingLoose.remove((Integer) big);
			rowTop -= items.get(big).height() + settings.verticalGap();

		}

		//what is left is shelf packed: tallest first, a new row when the next one would pass the width
		int x = 0 , rowHeight = 0;
		boolean firstInRow = true;
		for(int index : remainingLoose) {

			Item item = items.get(index);
			int itemLeft = firstInRow ? 0 : x + settings.looseHorizontalGap();
			if(!firstInRow && itemLeft + item.width() > width) {

				rowTop -= rowHeight + settings.verticalGap();
				itemLeft = 0;
				firstInRow = true;

			}

			if(firstInRow) rowHeight = item.height();
			firstInRow = false;

			left[index] = itemLeft;
			top[index] = rowTop;
			x = itemLeft + item.width();

		}

		return new Result(left , top);

	}

}
