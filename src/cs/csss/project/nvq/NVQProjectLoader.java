package cs.csss.project.nvq;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.LayerPixel;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import net.steelsoftworks.nvq.Document;
import net.steelsoftworks.nvq.Enumeration;
import net.steelsoftworks.nvq.Frame;
import net.steelsoftworks.nvq.LayerGrid;
import net.steelsoftworks.nvq.LayerType;
import net.steelsoftworks.nvq.TagType;

/**
 * Loads a project's nonvisual data from the NVQ document and the editor's data that {@link NVQBuilder} wrote into its project file.
 *
 * <p>
 * 	The editor's data is, with {@link java.io.DataOutputStream} encodings:
 * </p>
 * <pre>
 * int enumerations ; per enumeration: int entries , per entry: int color
 * int layer types ; per layer type: float opacity , int low color , int high color , int named bits , per bit: int color
 * int frames ; per frame: int layer types , per layer type: boolean locked , boolean hiding ; then int active layer type or -1
 * </pre>
 */
public final class NVQProjectLoader {

	private NVQProjectLoader() {}

	/**
	 * Adds the nonvisual data to a project whose artboards are already loaded.
	 *
	 * @param project a project being loaded
	 * @param nvq the NVQ document's bytes
	 * @param editorData the editor's data
	 * @throws IOException if the editor's data is cut short
	 * @throws net.steelsoftworks.nvq.NVQFormatException if the document is invalid
	 */
	@RenderThreadOnly public static void load(CSSSProject project , byte[] nvq , byte[] editorData) throws IOException {

		Document document = Document.load(nvq);
		DataInputStream editor = new DataInputStream(new ByteArrayInputStream(editorData));
		NonVisualSchema schema = project.nonVisualSchema();

		List<NVQEnumeration> enumerations = new ArrayList<>();
		int numberEnumerations = editor.readInt();
		for(int e = 0 ; e < document.enumerationCount() ; e++) {

			Enumeration x = document.enumeration(e);
			int colors = e < numberEnumerations ? editor.readInt() : 0;
			List<NVQEnumeration.Entry> entries = new ArrayList<>();
			for(int k = 0 ; k < x.size() ; k++) {

				int color = k < colors ? editor.readInt() : NonVisualValues.hashedColor(x.value(k));
				entries.add(new NVQEnumeration.Entry(x.value(k) , x.valueName(k) , color));

			}

			for(int k = x.size() ; k < colors ; k++) editor.readInt();
			NVQEnumeration enumeration = new NVQEnumeration(x.name() , entries);
			schema.addEnumeration(enumeration);
			enumerations.add(enumeration);

		}

		List<NonVisualLayerPrototype> layerTypes = new ArrayList<>();
		int numberLayerTypes = editor.readInt();
		for(int l = 0 ; l < document.layerTypeCount() ; l++) {

			LayerType x = document.layerType(l);
			float opacity = NonVisualLayerPrototype.DEFAULT_OPACITY;
			int low = -1 , high = -1 , bitColors = 0;
			if(l < numberLayerTypes) {

				opacity = editor.readFloat();
				low = editor.readInt();
				high = editor.readInt();
				bitColors = editor.readInt();

			}

			List<FlagBit> bits = new ArrayList<>();
			for(int k = 0 ; k < x.namedBitCount() ; k++) {

				int bit = x.namedBit(k);
				bits.add(new FlagBit(bit , x.bitName(bit) , k < bitColors ? editor.readInt() : NonVisualValues.hashedColor(bit)));

			}

			for(int k = x.namedBitCount() ; k < bitColors ; k++) editor.readInt();

			NonVisualLayerPrototype type = switch(x.kind()) {
				case ENUMERATED -> NonVisualLayerPrototype.enumerated(x.name() , x.bitWidth() , enumerations.get(x.enumerationIndex()));
				case FLAGS -> NonVisualLayerPrototype.flags(x.name() , x.bitWidth() , bits);
				case SCALAR -> NonVisualLayerPrototype.scalar(x.name() , x.bitWidth() , x.signed() , x.hasRange() , x.min() , x.max());
			};

			type.opacity(opacity);
			if(low != -1) type.gradient(low , high);
			project.addLayerType(type);
			layerTypes.add(type);

		}

		List<TagTypeDefinition> tagTypes = new ArrayList<>();
		for(int t = 0 ; t < document.tagTypeCount() ; t++) {

			TagType x = document.tagType(t);
			NVQEnumeration enumeration = x.enumerationIndex() >= 0 ? enumerations.get(x.enumerationIndex()) : null;
			TagTypeDefinition type = new TagTypeDefinition(x.name() , x.payloadKind() , x.hasRange() , x.min() , x.max() , enumeration);
			schema.addTagType(type);
			tagTypes.add(type);

		}

		//frames are named after artboards that aren't shallow copies, whose names are unique
		Map<String , Artboard> artboards = new HashMap<>();
		for(Iterator<Artboard> i = project.nonShallowCopiedArtboards() ; i.hasNext() ;) {

			Artboard x = i.next();
			artboards.put(x.name , x);

		}

		int numberFrames = editor.readInt();
		for(int f = 0 ; f < document.frameCount() ; f++) {

			Frame frame = document.frame(f);
			Artboard artboard = artboards.get(frame.name());
			if(artboard == null || artboard.width() != frame.width() || artboard.height() != frame.height()) {

				//the editor's data still has to be read past this frame's entry
				if(f < numberFrames) skipFrameEditorData(editor);
				continue;

			}

			FrameData data = artboard.frameData();
			data.origin(frame.originX() , frame.originY());
			for(int k = 0 ; k < frame.tagCount() ; k++) {

				data.addTag(data.tags().size() , new FrameData.Tag(tagTypes.get(frame.tagType(k)) , frame.tagPayload(k)));

			}

			for(int l = 0 ; l < layerTypes.size() ; l++) {

				if(document.bounds(f , l) == null) continue;
				NonVisualLayerPrototype type = layerTypes.get(l);
				NonVisualLayer layer = artboard.getNonVisualLayer(type);
				LayerGrid grid = document.toGrid(f , l);
				for(int j = 0 ; j < grid.height() ; j++) for(int i = 0 ; i < grid.width() ; i++) if(grid.isSet(i , j)) {

					LookupPixel cell = type.dataPalette().putOrGetColors(NonVisualValues.encode(grid.get(i , j)));
					layer.put(new LayerPixel(i , j , cell));

				}

			}

			if(f >= numberFrames) continue;
			int layersInData = editor.readInt();
			for(int l = 0 ; l < layersInData ; l++) {

				boolean locked = editor.readBoolean() , hiding = editor.readBoolean();
				if(l >= layerTypes.size()) continue;
				NonVisualLayer layer = artboard.getNonVisualLayer(layerTypes.get(l));
				if(locked) layer.lock();
				layer.hiding(hiding);

			}

			int active = editor.readInt();
			if(active >= 0 && active < layerTypes.size()) {

				NonVisualLayer layer = artboard.getNonVisualLayer(layerTypes.get(active));
				//as SwitchToNonVisualLayerEvent does: shallow copies share the image, so they must draw it with the same palette
				artboard.setActiveLayer(layer);
				project.forEachCopyOf(artboard , copy -> copy.setActiveLayer(layer));
				//the image still holds the visual composite, which only the layer's bounding box would otherwise replace
				artboard.setToCheckeredBackground();
				//showing a layer also unhides it, so a hidden active layer stays hidden
				if(!layer.hiding()) layer.show(artboard);

			}

		}

	}

	private static void skipFrameEditorData(DataInputStream editor) throws IOException {

		int layers = editor.readInt();
		for(int l = 0 ; l < layers ; l++) {

			editor.readBoolean();
			editor.readBoolean();

		}

		editor.readInt();

	}

}
