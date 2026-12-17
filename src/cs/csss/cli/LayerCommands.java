package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import cs.csss.editor.event.HideLayerEvent;
import cs.csss.editor.event.MoveLayerRankEvent;
import cs.csss.editor.event.SwitchToNonVisualLayerEvent;
import cs.csss.editor.event.SwitchToVisualLayerEvent;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.Layer;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.VisualLayer;
import cs.csss.project.VisualLayerPrototype;

/**
 * Commands about layers. Every artboard has a layer of each visual layer and each nonvisual layer type, all named alike, so a command names
 * the layer and the artboards: those given by {@code -artboard}, all of them with {@code -artboards all}, or else the current one. Scripts
 * draw into an artboard's active layer.
 */
final class LayerCommands {

	private static final String AREA = "Layers";

	private LayerCommands() {}

	static void register() {

		CliCommands.add(AREA , "-new-layer" , "NAME" , "Adds a visual layer to every artboard, at the lowest rank.")
			.details("Like adding a layer in the app, this can't be undone.")
			.run(LayerCommands::newLayer);

		targets(CliCommands.add(AREA , "-active-layer" , "LAYER" , "Makes a visual or nonvisual layer active, which is the one scripts draw into."))
			.run(LayerCommands::activeLayer);

		targets(CliCommands.add(AREA , "-hide-layer" , "LAYER" , "Hides a visual layer."))
			.run((context , invocation) -> hide(context , invocation , true));

		targets(CliCommands.add(AREA , "-show-layer" , "LAYER" , "Shows a hidden visual layer."))
			.run((context , invocation) -> hide(context , invocation , false));

		targets(CliCommands.add(AREA , "-layer-rank" , "LAYER RANK" , "Moves a visual layer to a rank; 0 is the top. It becomes active first."))
			.run(LayerCommands::rank);

	}

	private static CliCommand targets(CliCommand command) {

		return command
			.repeatable("-artboard" , "NAME" , "Applies to this artboard; otherwise to the current one.")
			.option("-artboards" , "all" , "Applies to every artboard.");

	}

	private static String newLayer(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		String name = invocation.value(0);
		if(name.isBlank()) throw new CliUsageException("a layer's name can't be blank.");
		for(Iterator<VisualLayerPrototype> x = project.visualLayers() ; x.hasNext() ; ) if(x.next().name().equals(name)) {

			throw new CliException("a visual layer is already named " + quote(name) + ".");

		}

		context.render(() -> project.createVisualLayer(name));
		return "added " + quote(name) + " to " + project.getNumberNonCopiedArtboards() + " artboards";

	}

	private static String activeLayer(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		String name = invocation.value(0);
		List<Artboard> targets = context.targets(invocation);
		int switched = 0;
		for(Artboard artboard : targets) {

			Layer layer = layer(artboard , name);
			if(artboard.isActiveLayer(layer)) continue;
			if(layer instanceof VisualLayer visual) context.push(new SwitchToVisualLayerEvent(artboard , project , visual));
			else context.push(new SwitchToNonVisualLayerEvent(artboard , project , (NonVisualLayer) layer));
			switched++;

		}

		return quote(name) + " is active on " + count(targets.size()) + (switched < targets.size() ? " (" + (targets.size() - switched) + " already)" : "");

	}

	private static String hide(CliContext context , Invocation invocation , boolean hide) {

		String name = invocation.value(0);
		List<Artboard> targets = context.targets(invocation);
		for(Artboard artboard : targets) {

			VisualLayer layer = visualLayer(artboard , name);
			//the event toggles the layer, so it is only pushed where the layer isn't already as asked
			if(layer.hiding() != hide) context.push(new HideLayerEvent(artboard , artboard.getLayerRank(layer)));

		}

		return quote(name) + " is " + (hide ? "hidden" : "shown") + " on " + count(targets.size());

	}

	private static String rank(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		String name = invocation.value(0);
		List<Artboard> targets = context.targets(invocation);
		int rank = invocation.integer(1 , "RANK" , 0 , Integer.MAX_VALUE);

		for(Artboard artboard : targets) {

			if(rank >= artboard.numberVisualLayers()) throw new CliException(
				quote(artboard.name) + " has " + artboard.numberVisualLayers() + " visual layers, so RANK must be from 0 to " +
				(artboard.numberVisualLayers() - 1) + "."
			);

		}

		for(Artboard artboard : targets) {

			VisualLayer layer = visualLayer(artboard , name);
			//the event moves the active layer
			if(!artboard.isActiveLayer(layer)) context.push(new SwitchToVisualLayerEvent(artboard , project , layer));
			if(artboard.getLayerRank(layer) != rank) context.push(new MoveLayerRankEvent(artboard , rank));

		}

		return quote(name) + " is at rank " + rank + " on " + count(targets.size());

	}

	private static Layer layer(Artboard artboard , String name) {

		Layer layer = findVisual(artboard , name);
		if(layer == null) layer = findNonVisual(artboard , name);
		if(layer == null) throw CliContext.notFound(quote(artboard.name) + " has no layer named " + quote(name) , name , layerNames(artboard , false));
		return layer;

	}

	private static VisualLayer visualLayer(Artboard artboard , String name) {

		VisualLayer layer = findVisual(artboard , name);
		if(layer != null) return layer;
		if(findNonVisual(artboard , name) != null) throw new CliException(quote(name) + " is a nonvisual layer; only visual layers are hidden and ranked.");
		throw CliContext.notFound(quote(artboard.name) + " has no visual layer named " + quote(name) , name , layerNames(artboard , true));

	}

	/*
	 * The names of an artboard's visual layers, and its nonvisual ones unless visualOnly, for suggesting a name.
	 */
	static List<String> layerNames(Artboard artboard , boolean visualOnly) {

		List<String> names = new ArrayList<>();
		for(Iterator<VisualLayer> x = artboard.visualLayers() ; x.hasNext() ; ) names.add(x.next().name);
		if(!visualOnly) for(Iterator<NonVisualLayer> x = artboard.nonVisualLayers() ; x.hasNext() ; ) names.add(x.next().name);
		return names;

	}

	//Artboard's own lookups by name throw for a missing layer
	static VisualLayer findVisual(Artboard artboard , String name) {

		for(Iterator<VisualLayer> x = artboard.visualLayers() ; x.hasNext() ; ) {

			VisualLayer layer = x.next();
			if(layer.name.equals(name)) return layer;

		}

		return null;

	}

	static NonVisualLayer findNonVisual(Artboard artboard , String name) {

		for(Iterator<NonVisualLayer> x = artboard.nonVisualLayers() ; x.hasNext() ; ) {

			NonVisualLayer layer = x.next();
			if(layer.name.equals(name)) return layer;

		}

		return null;

	}

	private static String count(int artboards) {

		return artboards + " artboard" + (artboards == 1 ? "" : "s");

	}

}
