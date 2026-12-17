package cs.csss.editor.event;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.ss.tiles.TileGroup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import cs.csss.editor.BreakApartLayout.Selector;
import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;

/**
 * Event for breaking an artboard apart into one new artboard per {@link Selector selector}, optionally putting the new artboards of each
 * group into a new animation or a tile set and removing the source. All of this is one undo step.
 * <p>
 * 	While done, this event may own the removed source, which is freed once the event can no longer be undone. While undone, it owns the
 * 	new artboards, which are freed once the event can no longer be redone.
 * </p>
 */
public class BreakApartEvent extends CSSSMemoryEvent {

	/**
	 * What a group's new artboards are collected into, which is at most one thing. Use the static methods to make one.
	 *
	 * @param animationName name of a new animation, or {@code null}
	 * @param tileSet an existing tile set, or {@code null}
	 * @param newTileSetName name of a new tile set, or {@code null}
	 * @param newTileSetOfGroup index of the group whose new tile set the artboards join, or -1
	 * @param pickerGroupName name of the picker group the artboards become in their tile set, or {@code null} for the default, the source's
	 * 		  name and the group's number
	 */
	public record GroupOutput(String animationName , TileSet tileSet , String newTileSetName , int newTileSetOfGroup , String pickerGroupName) {

		/**
		 * Returns an output that leaves a group's new artboards loose.
		 *
		 * @return An output.
		 */
		public static GroupOutput none() {

			return new GroupOutput(null , null , null , -1 , null);

		}

		/**
		 * Returns a copy of this output whose tile set gets a picker group of the given name instead of the default.
		 *
		 * @param name name of the picker group
		 * @return An output.
		 * @throws IllegalStateException if this output adds to no tile set.
		 */
		public GroupOutput withPickerGroupName(String name) {

			if(!addsToTileSet()) throw new IllegalStateException("This output adds to no tile set, so it makes no picker group.");
			return new GroupOutput(animationName , tileSet , newTileSetName , newTileSetOfGroup , Objects.requireNonNull(name));

		}

		/**
		 * Returns whether this output adds the group's new artboards to a tile set, existing or new.
		 *
		 * @return Whether this output adds to a tile set.
		 */
		public boolean addsToTileSet() {

			return tileSet != null || newTileSetName != null || newTileSetOfGroup >= 0;

		}

		/**
		 * Returns an output that puts a group's new artboards into a new animation.
		 *
		 * @param name name of the animation
		 * @return An output.
		 */
		public static GroupOutput animation(String name) {

			return new GroupOutput(Objects.requireNonNull(name) , null , null , -1 , null);

		}

		/**
		 * Returns an output that adds a group's new artboards to an existing tile set.
		 *
		 * @param set a tile set of the project
		 * @return An output.
		 */
		public static GroupOutput addTo(TileSet set) {

			return new GroupOutput(null , Objects.requireNonNull(set) , null , -1 , null);

		}

		/**
		 * Returns an output that adds a group's new artboards to the new tile set another group of the same break apart creates.
		 *
		 * @param group index of a group whose output is {@link #createTileSet(String) createTileSet}
		 * @return An output.
		 * @throws IllegalArgumentException if {@code group} is negative.
		 */
		public static GroupOutput addToNewSetOf(int group) {

			if(group < 0) throw new IllegalArgumentException("Group index " + group + " is negative.");
			return new GroupOutput(null , null , null , group , null);

		}

		/**
		 * Returns an output that adds a group's new artboards to a new tile set.
		 *
		 * @param name name of the tile set
		 * @return An output.
		 */
		public static GroupOutput createTileSet(String name) {

			return new GroupOutput(null , null , Objects.requireNonNull(name) , -1 , null);

		}

	}

	private final CSSSProject project;
	private final Artboard source;
	private final List<int[]> regions;
	private final int[] regionGroups;
	private final boolean skipEmpty;
	private final boolean removeSource;
	private final List<GroupOutput> outputs;

	private List<Artboard> pieces;
	//the artboards made by each group, in order, and the animation made for each group, if any
	private List<List<Artboard>> groupPieces;
	//the region of the source each artboard was made from, {left x , bottom y , width , height}
	private Map<Artboard , int[]> pieceRegions;
	private Animation[] animations;
	//the events that made tile sets and added tiles, in the order they were done
	private List<CSSSEvent> tileEvents;
	private RemoveArtboardEvent removeSourceEvent;

	//whether this event is done, which decides what shutDown frees
	private boolean applied = false;

	/**
	 * Creates a new break apart event.
	 *
	 * @param project the project
	 * @param source artboard to break apart; if it is a shallow copy, its source is broken apart instead
	 * @param selectors selectors of {@code source}, each of which becomes an artboard
	 * @param skipEmpty whether to skip selectors in which no layer of {@code source} has a pixel
	 * @param removeSource whether to remove {@code source} once it is broken apart
	 * @param outputs for each group, by its index, what its new artboards are collected into
	 * @throws NullPointerException if {@code project}, {@code source}, {@code selectors} or {@code outputs} is {@code null}.
	 * @throws IllegalArgumentException if any selector does not lie entirely on {@code source}.
	 */
	public BreakApartEvent(
		CSSSProject project ,
		Artboard source ,
		List<Selector> selectors ,
		boolean skipEmpty ,
		boolean removeSource ,
		List<GroupOutput> outputs
	) {

		super(true , false , (byte)(SHUTDOWN_ON_REMOVE_FROM_UNDO|SHUTDOWN_ON_REMOVE_FROM_REDO));

		this.project = Objects.requireNonNull(project);
		Objects.requireNonNull(source);
		this.source = project.isCopy(source) ? project.getSource(source) : source;

		for(Selector x : selectors) if(!x.valid()) throw new IllegalArgumentException(x + " is not on the source artboard.");
		regions = selectors.stream().map(x -> new int[] {x.x() , x.bottomY(this.source.height()) , x.width() , x.height()}).toList();
		regionGroups = selectors.stream().mapToInt(Selector::group).toArray();

		this.skipEmpty = skipEmpty;
		this.removeSource = removeSource;
		this.outputs = List.copyOf(outputs);
		animations = new Animation[this.outputs.size()];

	}

	@Override public void _do() {

		//the first time, the artboards are made; afterward the same ones are added back
		if(pieces == null) makePieces();
		else pieces.forEach(project::addLooseArtboard);

		for(int i = 0 ; i < animations.length ; i++) {

			List<Artboard> made = groupPieces.get(i);
			String animationName = outputs.get(i).animationName();
			if(animationName == null || made.isEmpty()) continue;

			if(animations[i] == null) animations[i] = project.createAnimation(animationName);
			else project.addAnimation(animations[i]);

			for(Artboard piece : made) project.appendArtboardToAnimation(animations[i] , piece);

		}

		//the first time, the tile events are made; afterward the same ones are redone, so events made after this one stay valid
		if(tileEvents == null) makeTileEvents();
		else tileEvents.forEach(CSSSEvent::_do);

		if(removeSource) {

			//made here rather than in the constructor so it remembers the animations the source is in at this time
			if(removeSourceEvent == null) removeSourceEvent = new RemoveArtboardEvent(project , source);
			removeSourceEvent._do();

		}

		if(project.currentArtboard() == null && !pieces.isEmpty()) project.currentArtboard(pieces.get(0));

		project.arrangeArtboards();
		applied = true;

	}

	/**
	 * Makes the artboards and sorts them by the group whose selector made them.
	 */
	private void makePieces() {

		List<Artboard> made = project.breakApart(source , source.name , regions , skipEmpty);

		pieces = new ArrayList<>();
		pieceRegions = new HashMap<>();
		groupPieces = new ArrayList<>();
		for(int i = 0 ; i < animations.length ; i++) groupPieces.add(new ArrayList<>());

		for(int i = 0 ; i < made.size() ; i++) {

			//skipped regions are null
			Artboard piece = made.get(i);
			if(piece == null) continue;

			pieces.add(piece);
			pieceRegions.put(piece , regions.get(i));
			if(regionGroups[i] < groupPieces.size()) groupPieces.get(regionGroups[i]).add(piece);

		}

	}

	/**
	 * Makes and does the events that put each group's artboards into tile sets, one at a time, since each records the state the last one left.
	 * Every new set is made first, so a group can join the new set of a later group; tiles are then added in group order, checked against the
	 * size rule. Last, each group's tiles become a picker group of their set.
	 */
	private void makeTileEvents() {

		tileEvents = new ArrayList<>();
		TileSet[] created = new TileSet[outputs.size()];
		//for each set, the groups that added to it: {group , index of its first add in tileEvents , number of adds}
		Map<TileSet , List<int[]>> setsGrouped = new LinkedHashMap<>();

		for(int i = 0 ; i < outputs.size() ; i++) {

			GroupOutput output = outputs.get(i);
			//a set that would get no tiles isn't made
			if(output.newTileSetName() == null || !newTileSetGetsPieces(i)) continue;

			CreateTileSetEvent create = new CreateTileSetEvent(project , output.newTileSetName());
			create._do();
			tileEvents.add(create);
			created[i] = create.set();

		}

		for(int i = 0 ; i < outputs.size() ; i++) {

			List<Artboard> made = groupPieces.get(i);
			GroupOutput output = outputs.get(i);
			int joined = output.newTileSetOfGroup();

			TileSet set;
			if(output.tileSet() != null) set = output.tileSet();
			else if(output.newTileSetName() != null) set = created[i];
			else if(joined >= 0 && joined < created.length) set = created[joined];
			else set = null;

			if(set == null || made.isEmpty()) continue;

			List<AddTileEvent> added = new ArrayList<>();
			for(Artboard piece : made) {

				//the menu checks sizes assuming every group makes artboards; skipping empty selectors can leave another group's sizes deciding
				if(!set.acceptsSize(piece.width() , piece.height())) continue;

				AddTileEvent add = new AddTileEvent(set , piece);
				add._do();
				tileEvents.add(add);
				added.add(add);

			}

			if(!added.isEmpty()) setsGrouped.computeIfAbsent(set , _ -> new ArrayList<>()).add(new int[] {i , tileEvents.size() - added.size() , added.size()});

		}

		//each group's tiles become a picker group of its set, laid out as its selectors were, once every tile is in so the cell size is final
		for(Map.Entry<TileSet , List<int[]>> entry : setsGrouped.entrySet()) {

			TileSet set = entry.getKey();
			List<TileGroup> groups = new ArrayList<>(set.groups());
			for(int[] range : entry.getValue()) {

				TileGroup group = group(set , range[0] , tileEvents.subList(range[1] , range[1] + range[2]));
				if(group != null) groups.add(group);

			}

			TileSetChangeEvent change = new TileSetChangeEvent(set , groups , set.terrains());
			change._do();
			tileEvents.add(change);

		}

	}

	/**
	 * Makes the picker group of the tiles one break apart group added to a set, in cells of the set, where the top-left cell is the one
	 * holding the top-left corner of the group's selectors.
	 */
	private TileGroup group(TileSet set , int groupIndex , List<CSSSEvent> adds) {

		int cellWidth = set.cellWidth() , cellHeight = set.cellHeight();
		if(cellWidth == 0) return null;

		int left = Integer.MAX_VALUE , top = Integer.MAX_VALUE , right = 0 , bottom = 0;
		for(CSSSEvent x : adds) {

			int[] region = pieceRegions.get(((AddTileEvent)x).artboard());
			int regionTop = source.height() - (region[1] + region[3]);
			left = Math.min(left , region[0]);
			top = Math.min(top , regionTop);
			right = Math.max(right , region[0] + region[2]);
			bottom = Math.max(bottom , regionTop + region[3]);

		}

		List<TileGroup.Entry> entries = new ArrayList<>();
		for(CSSSEvent x : adds) {

			AddTileEvent add = (AddTileEvent)x;
			int[] region = pieceRegions.get(add.artboard());
			int regionTop = source.height() - (region[1] + region[3]);
			entries.add(new TileGroup.Entry(add.tileId() , (region[0] - left) / cellWidth , (regionTop - top) / cellHeight));

		}

		int columns = Math.max(1 , (right - left + cellWidth - 1) / cellWidth) , rows = Math.max(1 , (bottom - top + cellHeight - 1) / cellHeight);
		return new TileGroup(pickerGroupName(groupIndex) , columns , rows , entries);

	}

	/**
	 * Returns the name of the picker group the group at {@code groupIndex} makes in its tile set: the name its output gives, or by default the
	 * source's name and the group's number, counting from 1.
	 *
	 * @param groupIndex index of a group
	 * @return The picker group's name.
	 */
	private String pickerGroupName(int groupIndex) {

		String given = outputs.get(groupIndex).pickerGroupName();
		return given != null ? given : source.name + " " + (groupIndex + 1);

	}

	/**
	 * Returns whether the new tile set of the group at {@code group} would get any artboards, from that group or from groups that join it.
	 */
	private boolean newTileSetGetsPieces(int group) {

		if(!groupPieces.get(group).isEmpty()) return true;
		for(int i = 0 ; i < outputs.size() ; i++) if(outputs.get(i).newTileSetOfGroup() == group && !groupPieces.get(i).isEmpty()) return true;
		return false;

	}

	@Override public void undo() {

		if(removeSourceEvent != null) removeSourceEvent.undo();
		//done first because removing an artboard that is a tile would otherwise take it out of its set outside these events
		for(int i = tileEvents.size() - 1 ; i >= 0 ; i--) tileEvents.get(i).undo();
		//returns the pieces to the loose artboards, from which they are then removed
		for(Animation x : animations) if(x != null) project.removeAnimation(x);
		for(Artboard piece : pieces) project.removeArtboard(piece);

		project.arrangeArtboards();
		applied = false;

	}

	@Override public void shutDown() {

		if(isFreed()) return;

		if(applied) removeSourceEvent.shutDown();
		else for(Artboard piece : pieces) piece.shutDown();

	}

	@Override public boolean isFreed() {

		if(applied) return removeSourceEvent == null || removeSourceEvent.isFreed();
		return pieces == null || pieces.stream().allMatch(Artboard::isFreed);

	}

	/**
	 * Returns the artboards this event made, or {@code null} if it has not been done yet.
	 *
	 * @return The artboards made by this event.
	 */
	public List<Artboard> pieces() {

		return pieces;

	}

	/**
	 * Returns the animations this event made, as a list of each group's animation, with {@code null} for groups that did not make one.
	 *
	 * @return The animations made by this event.
	 */
	public List<Animation> animations() {

		return Arrays.asList(animations.clone());

	}

}
