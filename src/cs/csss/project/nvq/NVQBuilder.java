package cs.csss.project.nvq;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import net.steelsoftworks.nvq.DocumentWriter;
import net.steelsoftworks.nvq.LayerGrid;

/**
 * Builds an NVQ document from a project's nonvisual data, for saving it in project files and for exporting it. Every artboard that isn't a
 * shallow copy becomes one frame, named after it; shallow copies share their source's frame.
 *
 * <p>
 * 	The document holds what NVQ defines. What only the editor needs, such as display colors and which layer is active, is written by
 * 	{@link #editorData()} to go beside it in project files, and read back by {@link NVQProjectLoader}.
 * </p>
 */
public final class NVQBuilder {

	/**
	 * The producer name written in exported documents' metadata.
	 */
	public static final String PRODUCER = "COLDSTEEL's Sprite Studio";

	private final CSSSProject project;
	private final DocumentWriter writer = new DocumentWriter();
	private final List<Artboard> frames = new ArrayList<>();
	private final Map<Artboard , Integer> frameIndices = new HashMap<>();

	/**
	 * Builds the schema and the frames of {@code project}'s nonvisual data. Safe to call off the render thread, since only the CPU copies of
	 * layers and palettes are read.
	 *
	 * @param project a project
	 * @throws net.steelsoftworks.nvq.NVQFormatException if the data breaks an NVQ rule, which the editor's checks are meant to prevent
	 */
	public NVQBuilder(CSSSProject project) {

		this.project = project;
		NonVisualSchema schema = project.nonVisualSchema();

		Map<NVQEnumeration , Integer> enumerationIndices = new HashMap<>();
		for(NVQEnumeration x : schema.enumerations()) {

			List<NVQEnumeration.Entry> entries = x.entries();
			int[] values = new int[entries.size()];
			String[] names = new String[entries.size()];
			for(int k = 0 ; k < values.length ; k++) {

				values[k] = entries.get(k).value();
				names[k] = entries.get(k).name();

			}

			enumerationIndices.put(x , writer.addEnumeration(x.name() , values , names));

		}

		List<NonVisualLayerPrototype> layerTypes = schema.layerTypes();
		for(NonVisualLayerPrototype x : layerTypes) switch(x.kind()) {

			case ENUMERATED -> writer.addEnumeratedLayer(x.name() , x.bitWidth() , enumerationIndices.get(x.enumeration()));
			case FLAGS -> {

				List<FlagBit> bits = x.bits();
				int[] bitNumbers = new int[bits.size()];
				String[] bitNames = new String[bits.size()];
				for(int k = 0 ; k < bitNumbers.length ; k++) {

					bitNumbers[k] = bits.get(k).bit();
					bitNames[k] = bits.get(k).name();

				}

				writer.addFlagsLayer(x.name() , x.bitWidth() , bitNumbers , bitNames);

			}

			case SCALAR -> {

				if(x.hasRange()) writer.addScalarLayer(x.name() , x.bitWidth() , x.signed() , x.min() , x.max());
				else writer.addScalarLayer(x.name() , x.bitWidth() , x.signed());

			}

		}

		Map<TagTypeDefinition , Integer> tagTypeIndices = new HashMap<>();
		for(TagTypeDefinition x : schema.tagTypes()) tagTypeIndices.put(x , switch(x.payloadKind()) {
			case NONE -> writer.addTagType(x.name());
			case INTEGER -> x.hasRange() ? writer.addIntegerTagType(x.name() , x.min() , x.max()) : writer.addIntegerTagType(x.name());
			case NAMED -> writer.addNamedTagType(x.name() , enumerationIndices.get(x.enumeration()));
		});

		for(Iterator<Artboard> artboards = project.nonShallowCopiedArtboards() ; artboards.hasNext() ; ) {

			Artboard artboard = artboards.next();
			int frame = writer.addFrame(artboard.name , artboard.width() , artboard.height());
			frames.add(artboard);
			frameIndices.put(artboard , frame);

			FrameData data = artboard.frameData();
			writer.setOrigin(frame , data.originX() , data.originY());
			for(FrameData.Tag tag : data.tags()) {

				//undoing past a tag type's deletion can bring back a tag of it; the type is gone, so the tag is too
				Integer type = tagTypeIndices.get(tag.type());
				if(type != null) writer.addTag(frame , type , tag.payload());

			}

			for(int l = 0 ; l < layerTypes.size() ; l++) {

				NonVisualLayerPrototype type = layerTypes.get(l);
				NonVisualLayer layer = artboard.getNonVisualLayer(type);
				if(layer.mods() == 0) continue;

				LayerGrid grid = new LayerGrid(artboard.width() , artboard.height());
				layer.forEachModification(pixel -> grid.set(
					pixel.textureX ,
					pixel.textureY ,
					NonVisualValues.decode(type.dataPalette().get(pixel.lookupX , pixel.lookupY) , type.signed())
				));

				writer.setLayerData(frame , l , grid);

			}

		}

	}

	/**
	 * Adds the project's animations, each entry pointing at the frame of its artboard's source, with durations rounded to whole
	 * milliseconds. Used for exporting; project files keep their animations themselves.
	 */
	public void addAnimations() {

		for(Iterator<Animation> animations = project.animations() ; animations.hasNext() ; ) {

			Animation animation = animations.next();
			int index = writer.addAnimation(animation.name());
			for(int k = 0 ; k < animation.numberFrames() ; k++) {

				writer.addEntry(index , frameOf(animation.getFrame(k).board()) , exportMillis(animation.frameDuration(k)));

			}

		}

	}

	/**
	 * Returns the frame index of an artboard, which for a shallow copy is its source's.
	 *
	 * @param artboard an artboard of the project
	 * @return Its frame index.
	 */
	public int frameOf(Artboard artboard) {

		Integer frame = frameIndices.get(project.isCopy(artboard) ? project.getSource(artboard) : artboard);
		if(frame == null) throw new IllegalArgumentException(artboard.name + " has no frame");
		return frame;

	}

	/**
	 * Returns the artboards that became frames, in frame order.
	 *
	 * @return The frames' artboards.
	 */
	public List<Artboard> frameArtboards() {

		return frames;

	}

	/**
	 * Returns the writer, to add more to the document or to write it.
	 *
	 * @return The document writer.
	 */
	public DocumentWriter writer() {

		return writer;

	}

	/**
	 * Rounds a frame duration to whole milliseconds as exports do, to the nearest with halves rounded away from zero.
	 *
	 * @param millis a duration, at least 0
	 * @return The duration in whole milliseconds.
	 */
	public static int exportMillis(float millis) {

		return (int) Math.min(Integer.MAX_VALUE , Math.floor(Math.max(0 , millis) + 0.5));

	}

	/**
	 * Returns what the editor keeps beside the NVQ document in project files: display colors and opacities, each frame's layers' lock and
	 * hide states, and which nonvisual layer each frame has active. {@link NVQProjectLoader} reads it.
	 *
	 * @return The editor's data, in the layout {@link NVQProjectLoader} documents.
	 */
	public byte[] editorData() {

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try(DataOutputStream out = new DataOutputStream(bytes)) {

			NonVisualSchema schema = project.nonVisualSchema();
			out.writeInt(schema.enumerations().size());
			for(NVQEnumeration x : schema.enumerations()) {

				out.writeInt(x.entries().size());
				for(NVQEnumeration.Entry entry : x.entries()) out.writeInt(entry.color());

			}

			out.writeInt(schema.layerTypes().size());
			for(NonVisualLayerPrototype x : schema.layerTypes()) {

				out.writeFloat(x.opacity());
				out.writeInt(x.lowColor());
				out.writeInt(x.highColor());
				out.writeInt(x.bits().size());
				for(FlagBit bit : x.bits()) out.writeInt(bit.color());

			}

			out.writeInt(frames.size());
			for(Artboard artboard : frames) {

				out.writeInt(schema.layerTypes().size());
				int active = -1;
				for(int l = 0 ; l < schema.layerTypes().size() ; l++) {

					Layer layer = artboard.getNonVisualLayer(schema.layerTypes().get(l));
					out.writeBoolean(layer.locked());
					out.writeBoolean(layer.hiding());
					if(artboard.activeLayer() == layer) active = l;

				}

				out.writeInt(active);

			}

		} catch(IOException e) {

			throw new UncheckedIOException(e);

		}

		return bytes.toByteArray();

	}

}
