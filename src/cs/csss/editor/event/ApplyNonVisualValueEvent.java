package cs.csss.editor.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.LayerPixel;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.nvq.NonVisualValues;
import net.steelsoftworks.nvq.LayerKind;

/**
 * Gives a nonvisual value to every texel that has art, on every artboard, in one layer type's layers: a quick start for hurtboxes and the
 * like, which can then be trimmed by hand. All artboards change in one undo step.
 *
 * <p>
 * 	A texel has art when any visual layer has a pixel there that isn't fully transparent. Hidden visual layers count only if asked.
 * 	Texels that already hold a value keep it, unless asked to replace it; a {@code FLAGS} value is instead added to the bits already
 * 	there. Shallow copies share their source's layers, so only artboards that aren't shallow copies are visited, and locked layers aren't
 * 	written.
 * </p>
 *
 * <p>
 * 	The first time, this visits every visual pixel of every artboard, in time linear in the number of pixels, and remembers each texel
 * 	it changed, before and after, in space linear in that number. Redoing and undoing only rewrite those texels.
 * </p>
 */
@RenderThreadOnly public class ApplyNonVisualValueEvent extends CSSSEvent {

	/**
	 * The texels one artboard's layer changed: their indices, and the pixel before ({@code null} if empty) and after.
	 */
	private record Changes(Artboard artboard , NonVisualLayer layer , int[] xs , int[] ys , LayerPixel[] before , LayerPixel[] after) {}

	private final CSSSProject project;
	private final NonVisualLayerPrototype type;
	private final long value;
	private final boolean replaceExisting , includeHiddenLayers;

	private List<Changes> changes;
	private int texelsChanged;

	/**
	 * Creates the event.
	 *
	 * @param project the project
	 * @param type the layer type whose layers receive the value
	 * @param value a value {@code type} accepts
	 * @param replaceExisting whether texels that already hold a value get {@code value} instead; otherwise they keep theirs, and a
	 * 		  {@code FLAGS} value's bits are added to them
	 * @param includeHiddenLayers whether pixels of hidden visual layers count as art
	 * @throws NullPointerException if {@code project} or {@code type} is {@code null}.
	 * @throws IllegalArgumentException if {@code type} doesn't accept {@code value}.
	 */
	public ApplyNonVisualValueEvent(
		CSSSProject project ,
		NonVisualLayerPrototype type ,
		long value ,
		boolean replaceExisting ,
		boolean includeHiddenLayers
	) {

		super(true , false);
		this.project = Objects.requireNonNull(project);
		this.type = Objects.requireNonNull(type);
		if(!type.accepts(value)) throw new IllegalArgumentException(type.name() + " doesn't accept " + value);
		this.value = value;
		this.replaceExisting = replaceExisting;
		this.includeHiddenLayers = includeHiddenLayers;

	}

	@Override public void _do() {

		//the first time, the changes are found and made; afterward the same pixels are put back
		if(changes == null) {

			changes = new ArrayList<>();
			Map<Long , LookupPixel> cells = new HashMap<>();
			project.forEachNonShallowCopiedArtboard(artboard -> apply(artboard , cells));
			return;

		}

		for(Changes x : changes) {

			for(int k = 0 ; k < x.xs.length ; k++) x.layer.put(x.after[k]);
			refresh(x);

		}

	}

	@Override public void undo() {

		if(changes == null) return;
		for(Changes x : changes) {

			for(int k = 0 ; k < x.xs.length ; k++) {

				if(x.before[k] != null) x.layer.put(x.before[k]);
				else if(x.layer.containsModificationTo(x.xs[k] , x.ys[k])) x.layer.remove(x.xs[k] , x.ys[k]);

			}

			refresh(x);

		}

	}

	/**
	 * Writes the value into {@code artboard}'s layer of the layer type wherever it has art, and remembers what changed.
	 */
	private void apply(Artboard artboard , Map<Long , LookupPixel> cells) {

		NonVisualLayer layer = artboard.getNonVisualLayer(type);
		if(layer == null || layer.locked()) return;

		boolean[] art = artMask(artboard);
		int width = artboard.width();
		ArtboardPalette data = type.dataPalette();
		List<int[]> positions = new ArrayList<>();
		List<LayerPixel> before = new ArrayList<>() , after = new ArrayList<>();
		for(int y = 0 ; y < artboard.height() ; y++) for(int x = 0 ; x < width ; x++) {

			if(!art[y * width + x] || !layer.canWrite(x , y)) continue;

			LayerPixel old = layer.get(x , y);
			long written = value;
			if(old != null && !replaceExisting) {

				if(type.kind() != LayerKind.FLAGS) continue;
				written |= NonVisualValues.decode(data.get(old) , type.signed());

			}

			LookupPixel cell = cells.computeIfAbsent(written , v -> data.putOrGetColors(NonVisualValues.encode(v)));
			if(old != null && old.compareTo(cell) == 0) continue;

			LayerPixel pixel = new LayerPixel(x , y , cell);
			layer.put(pixel);
			positions.add(new int[] {x , y});
			before.add(old);
			after.add(pixel);

		}

		if(positions.isEmpty()) return;

		int[] xs = new int[positions.size()] , ys = new int[positions.size()];
		for(int k = 0 ; k < xs.length ; k++) {

			xs[k] = positions.get(k)[0];
			ys[k] = positions.get(k)[1];

		}

		Changes made = new Changes(artboard , layer , xs , ys , before.toArray(LayerPixel[]::new) , after.toArray(LayerPixel[]::new));
		changes.add(made);
		texelsChanged += xs.length;
		refresh(made);

	}

	/**
	 * Returns, for each texel of {@code artboard} from the bottom row up, whether a visual layer has a pixel there that isn't fully
	 * transparent.
	 */
	private boolean[] artMask(Artboard artboard) {

		int width = artboard.width();
		boolean[] art = new boolean[width * artboard.height()];
		ArtboardPalette palette = project.visualPalette();
		int channels = palette.channelsPerPixel();
		artboard.forEachVisualLayer(layer -> {

			if(layer.hiding() && !includeHiddenLayers) return;
			layer.forEachModification(pixel -> {

				//palettes with one or three channels have no alpha, so every pixel of theirs is opaque
				if(channels % 2 == 0) {

					ColorPixel color = palette.get(pixel);
					if(Artboard.getAlphaForChannels(channels , color) == 0) return;

				}

				art[pixel.textureY * width + pixel.textureX] = true;

			});

		});

		return art;

	}

	/**
	 * Redraws the bounding box of the texels a layer changed.
	 */
	private static void refresh(Changes changes) {

		int left = Integer.MAX_VALUE , bottom = Integer.MAX_VALUE , right = -1 , top = -1;
		for(int k = 0 ; k < changes.xs.length ; k++) {

			left = Math.min(left , changes.xs[k]);
			bottom = Math.min(bottom , changes.ys[k]);
			right = Math.max(right , changes.xs[k]);
			top = Math.max(top , changes.ys[k]);

		}

		changes.artboard.refreshImage(left , bottom , right - left + 1 , top - bottom + 1);

	}

	/**
	 * Returns how many texels this event changed, once it has been done.
	 *
	 * @return Number of texels changed.
	 */
	public int texelsChanged() {

		return texelsChanged;

	}

}
