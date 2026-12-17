package cs.csss.editor;

import java.util.Iterator;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.PaletteArtboard;
import cs.csss.project.VisualLayer;

/**
 * Holds a copied region for the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush}, as one {@link Slice} for each layer that
 * was copied from.
 * <p>
 * 	Colors are stored rather than palette lookups, so a paste still shows what was copied after palette edits and works across artboards.
 * 	Nonvisual layers never exchange pixels with visual layers or with other nonvisual layers, so each slice remembers the kind of layer it
 * 	was copied from and only pastes into a layer of the same kind: a visual layer for a visual slice, or a layer of the same type (on any
 * 	artboard) for a nonvisual slice. When several layers were copied, a visual slice pastes into the visual layer with the same position
 * 	among the artboard's visual layers.
 * </p>
 * <p>
 * 	Cells stamped from the painter's palette are held as lookups instead, along with their colors. They are pasted as the same cells into
 * 	artboards, so the pasted pixels stay tied to the palette's texture, and as their colors into the palette editor.
 * </p>
 * <p>
 * 	The first slice is the primary slice, which the single-layer methods act on. It is the slice of the active layer when that was copied.
 * </p>
 */
public class RegionClipboard {

	/**
	 * Where a copy of a visual layer of an artboard came from: the layer and the position of the copy's bottom left pixel in it.
	 *
	 * @param artboard the artboard copied from
	 * @param layer the layer copied from
	 * @param leftX left x index of the copied region
	 * @param bottomY bottom y index of the copied region
	 */
	public record Source(Artboard artboard , Layer layer , int leftX , int bottomY) {}

	/**
	 * What one layer held in the copied region.
	 *
	 * @param type the layer type the slice came from, or {@code null} for a visual layer
	 * @param visualOrdinal for a visual slice, the position of its layer among the artboard's visual layers; otherwise -1
	 * @param colors the colors of the layer's pixels, indexed {@code [row][column]} from the bottom left, {@code null} where it had none
	 * @param cells {@code null}, or the nullable cells of the painter's palette held instead of looking colors up again
	 */
	public record Slice(NonVisualLayerPrototype type , int visualOrdinal , ColorPixel[][] colors , LookupPixel[][] cells) {}

	//null when nothing has been copied
	private Slice[] slices;
	private ArtboardPalette cellsPalette;

	//where the primary visual slice was copied from, kept for copies of a visual layer of an artboard so imports into the palette can remap them
	private Source source;

	//which positions of the region were selected, or null for all of them
	private boolean[][] mask;

	/**
	 * Copies the active layer's pixels in the given region of {@code artboard} to this clipboard, replacing its previous contents. Empty
	 * positions stay empty.
	 *
	 * @param artboard an artboard
	 * @param leftX left x index of the region
	 * @param bottomY bottom y index of the region
	 * @param width width of the region
	 * @param height height of the region
	 */
	@RenderThreadOnly public void copy(Artboard artboard , int leftX , int bottomY , int width , int height) {

		copy(artboard , leftX , bottomY , width , height , new Layer[] {artboard.activeLayer()} , null);

	}

	/**
	 * Copies the pixels of each of {@code layers} in the given region of {@code artboard} to this clipboard, replacing its previous
	 * contents. Hidden layers are copied like any other. Empty positions stay empty.
	 *
	 * @param artboard an artboard
	 * @param leftX left x index of the region
	 * @param bottomY bottom y index of the region
	 * @param width width of the region
	 * @param height height of the region
	 * @param layers the layers of {@code artboard} to copy from, at least one
	 * @param mask {@code null} to copy the whole region, or which positions of it to copy, indexed {@code [row][column]}
	 */
	@RenderThreadOnly public void copy(
		Artboard artboard ,
		int leftX ,
		int bottomY ,
		int width ,
		int height ,
		Layer[] layers ,
		boolean[][] mask
	) {

		Layer active = artboard.activeLayer();
		Slice[] copied = new Slice[layers.length];
		Source copiedSource = null;
		int count = 0;

		//the active layer's slice comes first so it is the primary slice
		for(int pass = 0 ; pass < 2 ; pass++) for(Layer layer : layers) {

			if((layer == active) != (pass == 0)) continue;

			ColorPixel[][] colors = colorsOf(artboard , layer , leftX , bottomY , width , height);
			if(mask != null) for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

				if(!mask[row][col]) colors[row][col] = null;

			}

			NonVisualLayerPrototype type = layer instanceof NonVisualLayer asNonVisual ? asNonVisual.prototype() : null;
			copied[count++] = new Slice(type , type == null ? ordinalOf(artboard , layer) : -1 , colors , null);

			if(copiedSource == null && type == null && !(artboard instanceof PaletteArtboard)) {

				copiedSource = new Source(artboard , layer , leftX , bottomY);

			}

		}

		slices = copied;
		source = copiedSource;
		this.mask = mask;

	}

	/**
	 * Returns the colors of the active layer's pixels in the given region of {@code artboard}, {@code null} where it has no pixel.
	 *
	 * @param artboard an artboard
	 * @param leftX left x index of the region
	 * @param bottomY bottom y index of the region
	 * @param width width of the region
	 * @param height height of the region
	 * @return Grid of colors indexed {@code [row][column]} from the bottom left.
	 */
	@RenderThreadOnly public static ColorPixel[][] colorsOf(Artboard artboard , int leftX , int bottomY , int width , int height) {

		return colorsOf(artboard , artboard.activeLayer() , leftX , bottomY , width , height);

	}

	/**
	 * Returns the colors of {@code layer}'s pixels in the given region of {@code artboard}, {@code null} where it has no pixel.
	 *
	 * @param artboard an artboard
	 * @param layer a layer of {@code artboard}
	 * @param leftX left x index of the region
	 * @param bottomY bottom y index of the region
	 * @param width width of the region
	 * @param height height of the region
	 * @return Grid of colors indexed {@code [row][column]} from the bottom left.
	 */
	@RenderThreadOnly public static ColorPixel[][] colorsOf(Artboard artboard , Layer layer , int leftX , int bottomY , int width , int height) {

		ArtboardPalette palette = layer.palette();
		LayerPixel[][] region = layer.get(leftX , bottomY , width , height);

		ColorPixel[][] copied = new ColorPixel[height][width];
		for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

			//palette pixels hold their own copy of the color, so later palette edits don't change the clipboard
			if(region[row][col] != null) copied[row][col] = palette.get(region[row][col]);

		}

		return copied;

	}

	/*
	 * The position of a visual layer among the artboard's visual layers, or -1 if it isn't one.
	 */
	private static int ordinalOf(Artboard artboard , Layer layer) {

		int ordinal = 0;
		Iterator<VisualLayer> visual = artboard.visualLayers();
		while(visual.hasNext()) {

			if(visual.next() == layer) return ordinal;
			ordinal++;

		}

		return -1;

	}

	/**
	 * Returns where this clipboard's contents were copied from if they are a copy of a visual layer of an artboard.
	 *
	 * @return {@code @Nullable} source of the contents.
	 */
	public Source source() {

		return source;

	}

	/**
	 * Returns which positions of the copied region were selected.
	 *
	 * @return {@code @Nullable} mask indexed {@code [row][column]}, or {@code null} if the whole region was.
	 */
	public boolean[][] mask() {

		return mask;

	}

	/**
	 * Replaces the contents of this clipboard with colors that are not from any layer, such as rasterized text. They paste like a copy
	 * from a visual layer.
	 *
	 * @param colors grid indexed {@code [row][column]} from the bottom left, {@code null} where there is no pixel
	 */
	public void setVisual(ColorPixel[][] colors) {

		slices = new Slice[] {new Slice(null , -1 , colors , null)};
		source = null;
		mask = null;

	}

	/**
	 * Replaces the contents of this clipboard with cells of a palette, which paste as those same cells into artboards and as their colors
	 * into the palette editor. They paste like a copy from a visual layer.
	 *
	 * @param cells grid indexed {@code [row][column]} from the bottom left, {@code null} where there is no pixel
	 * @param colors the colors of {@code cells}, in the same places
	 * @param palette the palette the cells belong to, the project's visual palette
	 */
	public void setCells(LookupPixel[][] cells , ColorPixel[][] colors , ArtboardPalette palette) {

		slices = new Slice[] {new Slice(null , -1 , colors , cells)};
		cellsPalette = palette;
		source = null;
		mask = null;

	}

	/**
	 * Returns whether anything has been copied.
	 *
	 * @return {@code true} if this clipboard holds a region.
	 */
	public boolean empty() {

		return slices == null;

	}

	/**
	 * Returns the number of layers' worth of pixels this clipboard holds.
	 *
	 * @return Number of slices, 0 if this clipboard is empty.
	 */
	public int sliceCount() {

		return slices == null ? 0 : slices.length;

	}

	/*
	 * Whether a slice may be pasted into a layer, which only depends on the kind of layer.
	 */
	private static boolean compatible(Slice slice , Layer layer) {

		if(layer == null) return false;
		if(slice.type() == null) return layer instanceof VisualLayer;

		//values only mean something in the layer type they came from
		return layer instanceof NonVisualLayer asNonVisual && asNonVisual.prototype() == slice.type();

	}

	/**
	 * Returns whether some of this clipboard's contents may be pasted into {@code layer}.
	 *
	 * @param layer a layer to paste into
	 * @return {@code true} if a slice of this clipboard was copied from the same kind of layer as {@code layer}.
	 */
	public boolean canPasteInto(Layer layer) {

		if(slices == null || layer == null) return false;
		for(Slice slice : slices) if(compatible(slice , layer)) return true;
		return false;

	}

	/**
	 * Returns the palette of {@code project} that this clipboard's primary slice is pasted into.
	 *
	 * @param project the current project
	 * @return Palette the contents belong in, or {@code null} if this clipboard is empty.
	 */
	public ArtboardPalette paletteIn(CSSSProject project) {

		return slices == null ? null : paletteIn(slices[0] , project);

	}

	private static ArtboardPalette paletteIn(Slice slice , CSSSProject project) {

		//the palette editor draws on an artboard whose layer has a palette of its own, and only it can be pasted into
		if(slice.type() == null && project.paletteEditing()) return project.paletteSet().shown().canvas().activeLayer().palette();
		if(slice.type() == null) return project.visualPalette();
		return slice.type().dataPalette();

	}

	/**
	 * Converts this clipboard's primary slice into lookups into {@code palette}, adding any colors it doesn't contain yet. Empty positions
	 * are {@code null}.
	 *
	 * @param palette the palette to paste into
	 * @return 2D array of lookups, indexed {@code [row][column]} from the bottom left.
	 */
	@RenderThreadOnly public LookupPixel[][] toLookups(ArtboardPalette palette) {

		return toLookups(slices[0] , palette);

	}

	/**
	 * Converts this clipboard into lookups for pasting into {@code targets}, each slice into its own palette, adding any colors the
	 * palettes don't contain yet.
	 * <p>
	 * 	A nonvisual target takes the slice of its layer type, and a visual target the slice with the same position among {@code target}'s
	 * 	visual layers. A clipboard holding one slice pastes into only one target, the active layer if it is a target and the slice can be
	 * 	pasted into it, otherwise the first target it can be pasted into. Given a single target that no slice pairs with, a visual target
	 * 	takes the first visual slice.
	 * </p>
	 *
	 * @param target the artboard to paste into
	 * @param targets layers of {@code target} to paste into
	 * @param project the current project
	 * @return Grids of lookups indexed {@code [target][row][column]}, parallel to {@code targets}; {@code null} for a target with no slice
	 * 		   pasted into it.
	 */
	@RenderThreadOnly public LookupPixel[][][] toLookups(Artboard target , Layer[] targets , CSSSProject project) {

		LookupPixel[][][] lookups = new LookupPixel[targets.length][][];
		if(slices == null) return lookups;

		if(slices.length == 1) {

			int pick = -1;
			for(int i = 0 ; i < targets.length && pick == -1 ; i++) {

				if(targets[i] == target.activeLayer() && compatible(slices[0] , targets[i])) pick = i;

			}

			for(int i = 0 ; i < targets.length && pick == -1 ; i++) if(compatible(slices[0] , targets[i])) pick = i;

			if(pick != -1) lookups[pick] = toLookups(slices[0] , paletteIn(slices[0] , project));
			return lookups;

		}

		for(int i = 0 ; i < targets.length ; i++) {

			Slice slice = sliceFor(target , targets[i]);
			if(slice == null && targets.length == 1 && targets[i] instanceof VisualLayer) slice = firstVisualSlice();
			if(slice != null) lookups[i] = toLookups(slice , paletteIn(slice , project));

		}

		return lookups;

	}

	/*
	 * The visual slices from the highest ranked layer down, if a preview should show them instead of the primary slice. That is when there
	 * is more than one slice, and the palette editor isn't open, and some slice is visual.
	 */
	private Slice[] previewedVisualSlices(CSSSProject project) {

		if(slices.length == 1 || project.paletteEditing()) return new Slice[0];

		return java.util.Arrays.stream(slices).filter(slice -> slice.type() == null)
			.sorted(java.util.Comparator.comparingInt(Slice::visualOrdinal)).toArray(Slice[]::new);

	}

	/**
	 * Converts this clipboard into the grids of lookups that show what pasting it looks like, to be drawn on top of one another so they
	 * blend as layers do. With one slice, or in the palette editor, that is just the primary slice. Otherwise it is the visual slices, the
	 * highest ranked layer's last, followed by the primary slice if that came from a nonvisual layer, whose values would have been showing
	 * over the art when they were copied.
	 *
	 * @param project the current project
	 * @return Grids to draw, lowest first, or {@code null} if this clipboard is empty.
	 */
	@RenderThreadOnly public RegionPreview.Quad[] previewStack(CSSSProject project) {

		if(slices == null) return null;

		ArtboardPalette primaryPalette = paletteIn(slices[0] , project);
		Slice[] visual = previewedVisualSlices(project);
		if(visual.length == 0) return new RegionPreview.Quad[] {new RegionPreview.Quad(toLookups(slices[0] , primaryPalette) , primaryPalette)};

		boolean valuesOnTop = slices[0].type() != null;
		RegionPreview.Quad[] stack = new RegionPreview.Quad[valuesOnTop ? visual.length + 1 : visual.length];
		for(int i = 0 ; i < visual.length ; i++) {

			stack[i] = new RegionPreview.Quad(toLookups(visual[visual.length - 1 - i] , project.visualPalette()) , project.visualPalette());

		}

		if(valuesOnTop) stack[visual.length] = new RegionPreview.Quad(toLookups(slices[0] , primaryPalette) , primaryPalette);
		return stack;

	}

	private Slice sliceFor(Artboard target , Layer layer) {

		if(layer instanceof NonVisualLayer asNonVisual) {

			for(Slice slice : slices) if(slice.type() == asNonVisual.prototype()) return slice;
			return null;

		}

		int ordinal = ordinalOf(target , layer);
		for(Slice slice : slices) if(slice.type() == null && slice.visualOrdinal() == ordinal) return slice;
		return null;

	}

	private Slice firstVisualSlice() {

		for(Slice slice : slices) if(slice.type() == null) return slice;
		return null;

	}

	private LookupPixel[][] toLookups(Slice slice , ArtboardPalette palette) {

		ColorPixel[][] colors = slice.colors();
		LookupPixel[][] lookups = new LookupPixel[colors.length][colors[0].length];
		if(slice.cells() != null && palette == cellsPalette) {

			for(int row = 0 ; row < lookups.length ; row++) System.arraycopy(slice.cells()[row] , 0 , lookups[row] , 0 , lookups[row].length);
			return lookups;

		}

		for(int row = 0 ; row < lookups.length ; row++) for(int col = 0 ; col < lookups[row].length ; col++) {

			if(colors[row][col] != null) lookups[row][col] = palette.putOrGetColors(colors[row][col]);

		}

		return lookups;

	}

	/**
	 * Returns the width of the copied region.
	 *
	 * @return Width of the copied region.
	 */
	public int width() {

		return slices == null ? 0 : slices[0].colors()[0].length;

	}

	/**
	 * Returns the height of the copied region.
	 *
	 * @return Height of the copied region.
	 */
	public int height() {

		return slices == null ? 0 : slices[0].colors().length;

	}

}
