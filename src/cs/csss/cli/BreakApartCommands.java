package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import cs.csss.editor.BreakApartLayout;
import cs.csss.editor.BreakApartLayout.Cell;
import cs.csss.editor.BreakApartLayout.Group;
import cs.csss.editor.BreakApartLayout.Selector;
import cs.csss.editor.BreakApartLayout.StartMode;
import cs.csss.editor.event.BreakApartEvent;
import cs.csss.editor.event.BreakApartEvent.GroupOutput;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;
import net.ss.tiles.TileGroup;

/**
 * Breaks an artboard apart into many, as the app's Break Apart dialogue does: groups of selectors, each group a run of same-sized cells
 * laid out from the source's top left, and what each group's new artboards are collected into. Select By Brush isn't available, since
 * there is nothing to click with; cells can still be added and removed by row and column.
 */
final class BreakApartCommands {

	private static final String AREA = "Break Apart";

	private BreakApartCommands() {}

	static void register() {

		CliCommands.add(AREA , "-break-apart" , "ARTBOARD" , "Cuts an artboard into new artboards, one per selector of its groups. Give -group at least once.")
			.option("-skip-empty" , "" , "Makes no artboard where no layer of the source has a pixel.")
			.option("-remove-source" , "" , "Removes the source artboard afterwards.")
			.option("-drop-overlapping" , "" , "Makes no artboard from a selector that overlaps one of an earlier group.")
			.block("-group" , "" , "Starts a group of selectors; the options after it describe the group.")
			.blockOption("-count" , "N" , "How many selectors the group has; 1 by default.")
			.blockOption("-size" , "W H" , "Each selector's size; 16 x 16 by default.")
			.blockOption("-gap" , "N" , "Pixels between selectors on a line; 0 by default.")
			.blockOption("-line-gap" , "N" , "Pixels between lines; by default the previous group's, or 0.")
			.blockOption("-columns" , "N" , "Makes the group rectangular, N selectors per line; otherwise lines wrap at the source's right edge.")
			.blockOption("-start" , "HOW" , "offset (the default), after-previous, beside-previous or new-row.")
			.blockOption("-offset" , "X Y" , "Moves the group from where -start places it, in pixels; may be negative.")
			.blockOption("-offset-in-sizes" , "" , "Counts -offset in steps of a selector and its gap instead of pixels.")
			.blockRepeatable("-add-cell" , "ROW COLUMN" , "Adds a selector at a cell of the group's grid, counted from its first selector.")
			.blockRepeatable("-remove-cell" , "ROW COLUMN" , "Removes the group's selector at a cell of its grid.")
			.blockOption("-to-animation" , "NAME" , "Puts the group's new artboards into a new animation.")
			.blockOption("-to-tile-set" , "NAME" , "Adds the group's new artboards to an existing tile set as tiles.")
			.blockOption("-to-new-tile-set" , "NAME" , "Adds the group's new artboards to a new tile set as tiles.")
			.blockOption("-to-set-of-group" , "N" , "Adds the group's new artboards to the new tile set of group N, counting from 1.")
			.blockOption("-group-name" , "NAME" , "Names the picker group the group becomes in its tile set; by default the source's name and the group's number.")
			.details(
				"Positions are pixels from the source's top left. The whole break apart is one undo step. A group sent to a tile set " +
				"becomes a picker group of the set, laid out as its selectors were, named by -group-name or after the source and the group's number."
			)
			.run(BreakApartCommands::breakApart);

	}

	/*
	 * Where a group's new artboards go: nowhere, an animation's name, an existing set, or the index of the group whose new set they join.
	 */
	private record Destination(GroupOutput output , TileSet existing , int newSetOf , String animationName , String newSetName) {}

	private static String breakApart(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		Artboard source = context.artboard(invocation.value(0));
		List<Switches> blocks = invocation.blocks();
		if(blocks.isEmpty()) throw new CliUsageException("give at least one -group.");

		List<Group> groups = new ArrayList<>();
		for(int i = 0 ; i < blocks.size() ; i++) groups.add(group(blocks.get(i) , i == 0));

		List<Destination> destinations = new ArrayList<>();
		for(int i = 0 ; i < blocks.size() ; i++) destinations.add(named(destination(project , blocks.get(i) , i , blocks.size()) , blocks.get(i) , i));
		checkDestinations(project , groups , destinations);
		checkPickerGroupNames(source , destinations);

		List<Selector> selectors = BreakApartLayout.compute(source.width() , source.height() , groups);
		if(invocation.has("-drop-overlapping")) {

			boolean[] overlapping = BreakApartLayout.overlapsEarlierGroup(selectors);
			List<Selector> kept = new ArrayList<>();
			for(int i = 0 ; i < overlapping.length ; i++) if(!overlapping[i]) kept.add(selectors.get(i));
			selectors = kept;

		}

		int invalid = 0;
		for(Selector x : selectors) if(!x.valid()) invalid++;
		if(invalid > 0) throw new CliException(invalid + (invalid == 1 ? " selector runs" : " selectors run") + " off " + quote(source.name) + ", which is " + source.width() + " x " + source.height() + ".");

		boolean skipEmpty = invocation.has("-skip-empty");
		//the lambda needs a variable that isn't reassigned
		List<Selector> laidOut = selectors;
		int empty = !skipEmpty ? 0 : context.render(() -> {

			int number = 0;
			for(Selector x : laidOut) if(source.regionIsEmpty(x.x() , x.bottomY(source.height()) , x.width() , x.height())) number++;
			return number;

		});

		int made = selectors.size() - empty;
		if(made == 0) throw new CliException(selectors.isEmpty() ? "the groups make no selectors." : "every selector is empty.");

		List<GroupOutput> outputs = new ArrayList<>();
		for(Destination x : destinations) outputs.add(x.output());
		int before = project.getNumberNonCopiedArtboards();
		context.push(new BreakApartEvent(project , source , selectors , skipEmpty , invocation.has("-remove-source") , outputs));

		String result = "made " + made + " artboard" + (made == 1 ? "" : "s") + " from " + quote(source.name);
		if(empty > 0) result += ", skipping " + empty + " empty";
		if(invocation.has("-remove-source")) result += ", and removed it";
		return result + "; the project has " + (project.getNumberNonCopiedArtboards()) + " artboards (was " + before + ")";

	}

	private static Group group(Switches block , boolean first) {

		Group group = new Group();
		group.count = block.optionInteger("-count" , 1 , 100_000 , 1);
		if(block.has("-size")) {

			group.width = Switches.integer(block.optionValues("-size").get(0) , "-size's W" , 1 , 100_000);
			group.height = Switches.integer(block.optionValues("-size").get(1) , "-size's H" , 1 , 100_000);

		}

		group.horizontalGap = block.optionInteger("-gap" , 0 , 100_000 , 0);
		if(block.has("-line-gap")) {

			group.autoVerticalGap = false;
			group.verticalGap = block.optionInteger("-line-gap" , 0 , 100_000 , 0);

		}

		if(block.has("-columns")) {

			group.rectangular = true;
			group.columns = block.optionInteger("-columns" , 1 , 100_000 , 1);

		}

		if(block.has("-start")) group.start = switch(block.option("-start").toLowerCase(Locale.ROOT)) {

			case "offset" -> StartMode.OFFSET;
			case "after-previous" -> StartMode.AFTER_PREVIOUS;
			case "beside-previous" -> StartMode.BESIDE_PREVIOUS;
			case "new-row" -> StartMode.NEW_ROW;
			default -> throw new CliUsageException("-start must be offset, after-previous, beside-previous or new-row, not \"" + block.option("-start") + "\".");

		};

		if(first && group.start != StartMode.OFFSET) throw new CliUsageException("the first -group starts at an offset; there is no previous group.");

		if(block.has("-offset")) {

			group.x = Switches.integer(block.optionValues("-offset").get(0) , "-offset's X" , -100_000 , 100_000);
			group.y = Switches.integer(block.optionValues("-offset").get(1) , "-offset's Y" , -100_000 , 100_000);

		}

		group.offsetInSizes = block.has("-offset-in-sizes");
		for(List<String> x : block.occurrences("-add-cell")) group.added.add(cell(x , "-add-cell"));
		for(List<String> x : block.occurrences("-remove-cell")) group.removed.add(cell(x , "-remove-cell"));
		return group;

	}

	private static Cell cell(List<String> values , String what) {

		return new Cell(Switches.integer(values.get(0) , what + "'s ROW" , 0 , 100_000) , Switches.integer(values.get(1) , what + "'s COLUMN" , 0 , 100_000));

	}

	private static Destination destination(CSSSProject project , Switches block , int index , int numberGroups) {

		int given = 0;
		for(String x : List.of("-to-animation" , "-to-tile-set" , "-to-new-tile-set" , "-to-set-of-group")) if(block.has(x)) given++;
		if(given > 1) throw new CliUsageException("group " + (index + 1) + " has more than one destination; give at most one -to option.");

		if(block.has("-to-animation")) {

			String name = block.option("-to-animation");
			return new Destination(GroupOutput.animation(name) , null , -1 , name , null);

		}

		if(block.has("-to-tile-set")) {

			String name = block.option("-to-tile-set");
			for(TileSet x : project.getTileSets()) if(x.name().equals(name)) return new Destination(GroupOutput.addTo(x) , x , -1 , null , null);
			throw CliContext.notFound("group " + (index + 1) + ": no tile set is named " + quote(name) , name , project.getTileSets().stream().map(TileSet::name).toList());

		}

		if(block.has("-to-new-tile-set")) {

			String name = block.option("-to-new-tile-set");
			return new Destination(GroupOutput.createTileSet(name) , null , index , null , name);

		}

		if(block.has("-to-set-of-group")) {

			int creator = block.optionInteger("-to-set-of-group" , 1 , numberGroups , 1) - 1;
			if(creator == index) throw new CliUsageException("group " + (index + 1) + " can't join its own new tile set; use -to-new-tile-set.");
			return new Destination(GroupOutput.addToNewSetOf(creator) , null , creator , null , null);

		}

		return new Destination(GroupOutput.none() , null , -1 , null , null);

	}

	/*
	 * Gives a destination the group's -group-name, which only a group that adds to a tile set can have.
	 */
	private static Destination named(Destination destination , Switches block , int index) {

		if(!block.has("-group-name")) return destination;

		String group = "group " + (index + 1) + ": ";
		String name = block.option("-group-name");
		if(!destination.output().addsToTileSet()) {

			throw new CliUsageException(group + "-group-name names the picker group of a tile set; give it with -to-tile-set, -to-new-tile-set or -to-set-of-group.");

		}

		if(name.isBlank()) throw new CliUsageException(group + "a picker group's name can't be blank.");
		GroupOutput output = destination.output().withPickerGroupName(name);
		return new Destination(output , destination.existing() , destination.newSetOf() , destination.animationName() , destination.newSetName());

	}

	/*
	 * The names given with -group-name must be free in their set: not a group the set already has, and not the name of another group of this
	 * break apart that adds to the same set, whether given or the default, the source's name and the group's number.
	 */
	private static void checkPickerGroupNames(Artboard source , List<Destination> destinations) {

		for(int i = 0 ; i < destinations.size() ; i++) {

			Destination x = destinations.get(i);
			String name = x.output().pickerGroupName();
			if(name == null) continue;

			String group = "group " + (i + 1) + ": ";
			if(x.existing() != null) for(TileGroup existing : x.existing().groups()) if(existing.name().equals(name)) {

				throw new CliException(group + quote(x.existing().name()) + " already has a picker group named " + quote(name) + "; choose another -group-name, or -rename-tile-group first.");

			}

			for(int j = 0 ; j < destinations.size() ; j++) {

				Destination other = destinations.get(j);
				if(j == i || !other.output().addsToTileSet() || !sameSet(x , other)) continue;

				String otherName = other.output().pickerGroupName() != null ? other.output().pickerGroupName() : source.name + " " + (j + 1);
				if(otherName.equals(name)) throw new CliException(group + "group " + (j + 1) + " adds to the same tile set and its picker group is also named " + quote(name) + ".");

			}

		}

	}

	/*
	 * The dialogue's checks: animation and tile set names are free and not repeated, a group joins only a group that makes a set, and every
	 * group's size fits the set it adds to by the size rule, counting the groups before it that add to the same set.
	 */
	private static void checkDestinations(CSSSProject project , List<Group> groups , List<Destination> destinations) {

		Set<String> animations = new HashSet<>();
		for(Iterator<Animation> x = project.animations() ; x.hasNext() ; ) animations.add(x.next().name());
		Set<String> newSets = new HashSet<>();

		for(int i = 0 ; i < destinations.size() ; i++) {

			Destination x = destinations.get(i);
			String group = "group " + (i + 1) + ": ";
			if(x.animationName() != null) {

				if(x.animationName().isBlank()) throw new CliUsageException(group + "the animation needs a name.");
				if(!animations.add(x.animationName())) throw new CliException(group + "an animation named " + quote(x.animationName()) + " already exists, or an earlier group makes one.");

			}

			if(x.newSetName() != null) {

				if(x.newSetName().isBlank()) throw new CliUsageException(group + "the tile set needs a name.");
				if(!project.canNameTileSet(null , x.newSetName()) || !newSets.add(x.newSetName())) {

					throw new CliException(group + "a tile set named " + quote(x.newSetName()) + " already exists, or an earlier group makes one.");

				}

			}

			if(x.existing() == null && x.newSetOf() >= 0 && x.newSetOf() != i && destinations.get(x.newSetOf()).newSetName() == null) {

				throw new CliException(group + "group " + (x.newSetOf() + 1) + " doesn't make a new tile set.");

			}

			if((x.existing() != null || x.newSetOf() >= 0) && !fits(groups , destinations , i)) {

				String set = x.existing() != null ? quote(x.existing().name()) : quote(destinations.get(x.newSetOf()).newSetName());
				throw new CliException(group + "its " + groups.get(i).width + " x " + groups.get(i).height + " size doesn't fit " + set + " by the size rule.");

			}

		}

	}

	/*
	 * Whether the group at index can join its set: with the set's tiles and those of the earlier groups that add to the same set, every
	 * tile's width and height must be whole multiples of the smallest.
	 */
	private static boolean fits(List<Group> groups , List<Destination> destinations , int index) {

		Group group = groups.get(index);
		Destination own = destinations.get(index);
		TileSet set = own.existing();
		int cellWidth = group.width , cellHeight = group.height;
		if(set != null && set.cellWidth() != 0) {

			cellWidth = Math.min(cellWidth , set.cellWidth());
			cellHeight = Math.min(cellHeight , set.cellHeight());

		}

		for(int i = 0 ; i < index ; i++) if(sameSet(destinations.get(i) , own)) {

			cellWidth = Math.min(cellWidth , groups.get(i).width);
			cellHeight = Math.min(cellHeight , groups.get(i).height);

		}

		if(group.width % cellWidth != 0 || group.height % cellHeight != 0) return false;
		for(int i = 0 ; i < index ; i++) if(sameSet(destinations.get(i) , own) && (groups.get(i).width % cellWidth != 0 || groups.get(i).height % cellHeight != 0)) {

			return false;

		}

		return set == null || set.fitsWith(cellWidth , cellHeight , cellWidth , cellHeight);

	}

	private static boolean sameSet(Destination a , Destination b) {

		if(a.existing() != null || b.existing() != null) return a.existing() == b.existing();
		return a.newSetOf() >= 0 && a.newSetOf() == b.newSetOf();

	}

}
