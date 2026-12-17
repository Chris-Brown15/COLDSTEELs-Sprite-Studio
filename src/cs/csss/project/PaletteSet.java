package cs.csss.project;

import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.project.ArtboardPalette.CellLayout;

/**
 * The visual palettes of a project and the layout they share.
 *
 * <p>
 * 	The first palette is the primary one, the project's visual palette, which every visual layer refers to. The others are variants: they
 * 	hold their own colors in the same cells, so a frame drawn from the primary can be shown with any of them, the way a model can be given
 * 	another texture. Artboards are drawn with the {@link #shown() shown} palette.
 * </p>
 * <p>
 * 	The layout is the list of {@link Subregion}s. New colors are appended only to cells that are outside every subregion and empty in every
 * 	palette, and the same color is written into every palette at that cell, so frames show something sensible whichever palette is shown.
 * 	Colors inside subregions are never found by plain drawing.
 * </p>
 * <p>
 * 	Each palette has a {@link PaletteArtboard} that the palette editor draws on. Lists are changed on the render thread and read by the UI.
 * </p>
 */
public class PaletteSet {

	/**
	 * One palette of a set, with its name and the artboard it is edited on.
	 */
	public static final class Entry {

		private volatile String name;
		private final ArtboardPalette palette;
		private final PaletteArtboard canvas;

		private Entry(String name , ArtboardPalette palette , PaletteArtboard canvas) {

			this.name = name;
			this.palette = palette;
			this.canvas = canvas;

		}

		/**
		 * Returns the name of this palette.
		 *
		 * @return Name of this palette.
		 */
		public String name() {

			return name;

		}

		/**
		 * Returns the palette.
		 *
		 * @return The palette.
		 */
		public ArtboardPalette palette() {

			return palette;

		}

		/**
		 * Returns the artboard the palette editor edits this palette on.
		 *
		 * @return The palette's artboard.
		 */
		public PaletteArtboard canvas() {

			return canvas;

		}

	}

	private final List<Entry> entries = new CopyOnWriteArrayList<>();
	private final List<Subregion> subregions = new CopyOnWriteArrayList<>();
	//cells inside any subregion
	private final BitSet reserved = new BitSet();
	private volatile int shownIndex = 0;
	private volatile Subregion solo;
	//whether a palette was edited since blended colors were last recomputed
	private volatile boolean editedSinceRefresh = false;

	private final CellLayout layout = new CellLayout() {

		@Override public boolean freeForAppend(ArtboardPalette palette , int slot) {

			if(reserved.get(slot)) return false;
			for(Entry x : entries) if(x.palette.occupiedCells().get(slot)) return false;
			return true;

		}

		@Override public boolean findable(ArtboardPalette palette , int slot) {

			return !reserved.get(slot);

		}

		@Override public void appended(ArtboardPalette palette , int slot , ColorPixel color) {

			int x = slot % palette.width() , y = slot / palette.width();
			for(Entry entry : entries) {

				if(entry.palette != palette) {

					entry.palette.putCell(x , y , color);
					entry.palette.uploadRegion(x , y , 1 , 1);

				}

				entry.canvas.mirror(x , y , color);

			}

		}

		@Override public void popped(ArtboardPalette palette , int slot) {

			int x = slot % palette.width() , y = slot / palette.width();
			for(Entry entry : entries) {

				if(entry.palette != palette) {

					entry.palette.clearCell(x , y);
					entry.palette.uploadRegion(x , y , 1 , 1);

				}

				entry.canvas.mirror(x , y , null);

			}

		}

	};

	/**
	 * Creates a set whose primary palette is {@code primary}, which must be initialized.
	 *
	 * @param primary the project's visual palette
	 */
	@RenderThreadOnly PaletteSet(ArtboardPalette primary) {

		entries.add(new Entry("Primary" , primary , new PaletteArtboard(this , primary)));
		primary.set = this;
		primary.layout(layout);

	}

	/**
	 * Returns the primary palette's entry.
	 *
	 * @return The primary entry.
	 */
	public Entry primary() {

		return entries.get(0);

	}

	/**
	 * Returns the entry of the palette artboards are drawn with.
	 *
	 * @return The shown entry.
	 */
	public Entry shown() {

		int index = shownIndex;
		return index < entries.size() ? entries.get(index) : entries.get(0);

	}

	/**
	 * Returns the index of the shown palette.
	 *
	 * @return Index of the shown palette.
	 */
	public int shownIndex() {

		return Math.min(shownIndex , entries.size() - 1);

	}

	/**
	 * Makes the palette at {@code index} the one artboards are drawn with and the palette editor edits.
	 *
	 * @param index index of a palette of this set
	 */
	public void show(int index) {

		Objects.checkIndex(index , entries.size());
		shownIndex = index;

	}

	/**
	 * Returns the palettes of this set, primary first. The list must not be modified.
	 *
	 * @return The entries of this set.
	 */
	public List<Entry> entries() {

		return entries;

	}

	/**
	 * Returns the entry whose palette is {@code palette}, or {@code null} if none is.
	 *
	 * @param palette a palette
	 * @return The entry of {@code palette}.
	 */
	public Entry entryOf(ArtboardPalette palette) {

		for(Entry x : entries) if(x.palette == palette) return x;
		return null;

	}

	/**
	 * Creates a palette holding the same colors as the shown one, with its own artboard, without adding it to this set.
	 *
	 * @param name name of the new palette
	 * @return The new entry.
	 */
	@RenderThreadOnly public Entry copyOfShown(String name) {

		return copyOf(shown().palette , name);

	}

	/**
	 * Creates a palette holding the same colors as {@code source}, with its own artboard, without adding it to this set.
	 *
	 * @param source palette to copy
	 * @param name name of the new palette
	 * @return The new entry.
	 */
	@RenderThreadOnly public Entry copyOf(ArtboardPalette source , String name) {

		ArtboardPalette copy = new ArtboardPalette(source.channelsPerPixel() , source.width() , source.height());
		copy.initialize();
		BitSet occupied = source.occupiedCells();
		for(int slot = occupied.nextSetBit(2) ; slot >= 0 ; slot = occupied.nextSetBit(slot + 1)) {

			int x = slot % source.width() , y = slot / source.width();
			copy.putCell(x , y , source.get(x , y));

		}

		copy.uploadRegion(0 , 0 , copy.width() , copy.height());
		copy.set = this;
		return new Entry(name , copy , new PaletteArtboard(this , copy));

	}

	/**
	 * Creates an empty palette with its own artboard, without adding it to this set. Used when loading.
	 *
	 * @param name name of the new palette
	 * @return The new entry.
	 */
	@RenderThreadOnly public Entry emptyPalette(String name) {

		ArtboardPalette palette = new ArtboardPalette(primary().palette.channelsPerPixel() , primary().palette.width() , primary().palette.height());
		palette.initialize();
		palette.set = this;
		return new Entry(name , palette , new PaletteArtboard(this , palette));

	}

	/**
	 * Adds {@code entry} to this set at {@code index}, which is at least 1 since the primary stays first.
	 *
	 * @param index position of the new palette
	 * @param entry an entry made by this set
	 */
	@RenderThreadOnly public void add(int index , Entry entry) {

		//every canvas sits where the primary's does, so showing another palette in the palette editor doesn't move it
		PaletteArtboard primaryCanvas = entries.get(0).canvas;
		entry.canvas.translate((int) (primaryCanvas.leftX() - entry.canvas.leftX()) , (int) (primaryCanvas.bottomY() - entry.canvas.bottomY()));
		entries.add(Math.clamp(index , 1 , entries.size()) , entry);

	}

	/**
	 * Removes {@code entry} from this set. The primary can't be removed. If it was shown, the primary is shown instead.
	 *
	 * @param entry an entry of this set
	 * @return The index the entry had, or -1 if it was not in this set or is the primary.
	 */
	@RenderThreadOnly public int remove(Entry entry) {

		int index = entries.indexOf(entry);
		if(index <= 0) return -1;
		Entry shown = shown();
		entries.remove(index);
		shownIndex = shown == entry ? 0 : entries.indexOf(shown);
		return index;

	}

	/**
	 * Renames {@code entry}.
	 *
	 * @param entry an entry of this set
	 * @param name its new name
	 */
	public void rename(Entry entry , String name) {

		entry.name = Objects.requireNonNull(name);

	}

	/**
	 * Returns the subregions of this set, in the order they were made. The list must not be modified.
	 *
	 * @return The subregions.
	 */
	public List<Subregion> subregions() {

		return subregions;

	}

	/**
	 * Adds {@code subregion} at {@code index}, then updates which cells new colors may use.
	 *
	 * @param index position in the list of subregions
	 * @param subregion a subregion
	 */
	@RenderThreadOnly public void addSubregion(int index , Subregion subregion) {

		subregions.add(Math.clamp(index , 0 , subregions.size()) , subregion);
		layoutChanged();

	}

	/**
	 * Removes {@code subregion}, then updates which cells new colors may use. If it was soloed, nothing is soloed after.
	 *
	 * @param subregion a subregion of this set
	 * @return The index it had, or -1 if it was not in this set.
	 */
	@RenderThreadOnly public int removeSubregion(Subregion subregion) {

		int index = subregions.indexOf(subregion);
		if(index == -1) return -1;
		subregions.remove(index);
		if(solo == subregion) solo = null;
		layoutChanged();
		return index;

	}

	/**
	 * Renames {@code subregion} and sets its rectangle, then updates which cells new colors may use.
	 *
	 * @param subregion a subregion of this set
	 * @param name its new name
	 * @param leftX left x index
	 * @param bottomY bottom y index
	 * @param width width
	 * @param height height
	 */
	@RenderThreadOnly public void editSubregion(Subregion subregion , String name , int leftX , int bottomY , int width , int height) {

		subregion.name(name);
		subregion.set(leftX , bottomY , width , height);
		layoutChanged();

	}

	private void layoutChanged() {

		reserved.clear();
		for(Subregion x : subregions) for(int row = 0 ; row < x.height() ; row++) {

			int start = (x.bottomY() + row) * ArtboardPalette.MAX_WIDTH + x.leftX();
			reserved.set(start , start + x.width());

		}

		primary().palette.reindex();

	}

	/**
	 * Returns whether the cell at the given indices is inside any subregion.
	 *
	 * @param x x index of a cell
	 * @param y y index of a cell
	 * @return Whether the cell is reserved by a subregion.
	 */
	public boolean isReserved(int x , int y) {

		return reserved.get(y * ArtboardPalette.MAX_WIDTH + x);

	}

	/**
	 * Returns the smallest subregion containing the given cell, or {@code null} if none does.
	 *
	 * @param x x index of a cell
	 * @param y y index of a cell
	 * @return The smallest subregion containing the cell.
	 */
	public Subregion smallestContaining(int x , int y) {

		Subregion smallest = null;
		for(Subregion region : subregions) if(region.contains(x , y)) {

			if(smallest == null || region.width() * region.height() < smallest.width() * smallest.height()) smallest = region;

		}

		return smallest;

	}

	/**
	 * Returns the soloed subregion, outside of which the palette editor can't draw, or {@code null} if none is soloed.
	 *
	 * @return The soloed subregion.
	 */
	public Subregion solo() {

		return solo;

	}

	/**
	 * Solos {@code subregion}, or stops soloing if it's {@code null}.
	 *
	 * @param subregion {@code @Nullable} subregion of this set
	 */
	public void solo(Subregion subregion) {

		solo = subregion;

	}

	/**
	 * Records that a palette of this set was edited directly, so colors blended from it may be stale.
	 */
	void edited() {

		editedSinceRefresh = true;

	}

	/**
	 * Returns whether a palette was edited since the last call, and clears the record.
	 *
	 * @return Whether blended colors should be recomputed.
	 */
	boolean takeEdited() {

		boolean edited = editedSinceRefresh;
		editedSinceRefresh = false;
		return edited;

	}

	/**
	 * Frees the palettes other than the primary, and every palette artboard. The primary is freed by its project.
	 */
	@RenderThreadOnly void shutDown() {

		for(Entry x : entries) {

			x.canvas.shutDown();
			if(x != primary()) x.palette.shutDown();

		}

	}

}
