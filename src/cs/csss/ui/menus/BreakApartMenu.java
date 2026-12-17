package cs.csss.ui.menus;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_edit_string;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_radio_text;
import static org.lwjgl.nuklear.Nuklear.nk_slider_int;
import static org.lwjgl.nuklear.Nuklear.nk_spacing;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_text_colored;
import static org.lwjgl.system.MemoryUtil.memCalloc;
import static org.lwjgl.system.MemoryUtil.memCallocInt;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static sc.core.ui.SCUIConstants.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.BreakApartBrushTarget;
import cs.csss.editor.BreakApartLayout;
import cs.csss.editor.BreakApartLayout.Cell;
import cs.csss.editor.BreakApartLayout.Destination;
import cs.csss.editor.BreakApartLayout.Group;
import cs.csss.editor.BreakApartLayout.Preview;
import cs.csss.editor.BreakApartLayout.Selector;
import cs.csss.editor.BreakApartLayout.StartMode;
import cs.csss.editor.BreakApartRender;
import cs.csss.editor.Editor;
import cs.csss.editor.event.BreakApartEvent;
import cs.csss.editor.event.BreakApartEvent.GroupOutput;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;
import sc.core.SCShutDown;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Menu for breaking an artboard, such as an imported sprite sheet, apart into many artboards. The menu edits a list of
 * {@link Group groups} of selectors, which are drawn over the artboard as they are edited. See {@link BreakApartLayout} for how
 * selectors are placed.
 */
public class BreakApartMenu extends Dialogue implements SCShutDown , BreakApartBrushTarget {

	private static final int
		MAX_VALUE = 9999 ,
		ROW_HEIGHT = 25 ,
		NAME_CAPACITY = 128 ,
		COMBO_ITEM_HEIGHT = 40 ,
		MAX_COMBO_HEIGHT = 240;

	private static final String
		ANIMATION_NAME = " Animation " ,
		TILE_SET_NAME = " Tile Set ";

	//settings from the last time the menu closed, kept for the rest of the session
	private static List<Group> lastGroups = null;
	private static boolean
		lastSkipEmpty = true ,
		lastRemoveSource = false ,
		lastDropOverlapping = false;

	private static boolean open = false;

	//the menu not yet freed, so the program can free it if it closes first, even between the menu closing and its deferred shut down
	private static BreakApartMenu current = null;

	/**
	 * Returns whether a break apart menu is open.
	 *
	 * @return {@code true} if a break apart menu is open.
	 */
	public static boolean isOpen() {

		return open;

	}

	private final SCUserInterface ui;
	private final SCNuklear nuklear;
	private final Editor editor;
	private final CSSSProject project;
	private final Artboard source;

	private final List<Group> groups = new ArrayList<>();
	private boolean
		skipEmpty = lastSkipEmpty ,
		removeSource = lastRemoveSource ,
		dropOverlapping = lastDropOverlapping;

	//the selectors last laid out and what is derived from them, remade only when they change, since finding overlaps compares pairs
	private List<Selector> laidOut = null , kept = null;
	private boolean[] overlapping = null;
	private boolean anyOverlapping = false;

	//whether the editor's brush is sending clicks here, and the index of the group they add to and remove from, or -1
	private boolean brushing = false;
	//what the current stroke does, decided by its first cell, and the last cell it changed
	private boolean paintAdds = true;
	private Cell lastPainted = null;
	//the outline last given to the editor, so it is only replaced when it changes
	private int hoverX , hoverTop , hoverWidth , hoverHeight , hoverColor;
	private boolean hovering = false;

	//the destination fields of each group, by the group's index
	private final List<DestinationFields> destinations = new ArrayList<>();

	//how many groups the copy button copies, and the slider's value holder
	private int copyCount = 1;
	private final int[] copyCountSlider = new int[1];

	private Preview preview;
	private String[] destinationProblems = new String[0];
	private boolean finished = false , freed = false;

	/**
	 * Creates and shows a break apart menu.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project
	 * @param source the artboard to break apart
	 */
	public BreakApartMenu(Editor editor , SCNuklear nuklear , CSSSProject project , Artboard source) {

		open = true;
		current = this;

		this.editor = editor;
		this.nuklear = nuklear;
		this.project = project;
		this.source = project.isCopy(source) ? project.getSource(source) : source;

		if(lastGroups != null) for(Group x : lastGroups) groups.add(x.copy());
		else groups.add(defaultGroup());

		destinations.add(new DestinationFields(source.name + ANIMATION_NAME + "1" , source.name + TILE_SET_NAME + "1" , null));
		for(int i = 1 ; i < groups.size() ; i++) destinations.add(destinationsAfter(destinations.get(i - 1) , null , null));

		ui = new SCUserInterface(nuklear , "Break Apart " + this.source.name , 0.205f , 0.12f , 0.24f , 0.7f);
		ui.flags = UI_TITLED|UI_BORDERED;

		ui.attachedLayout(context -> {

			//the source can be removed, for example by an undo, while the menu is open
			if(this.source.isFreed()) {

				close();
				return;

			}

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	/**
	 * Makes the first group for a source that has no remembered settings: 32 by 32 selectors, or smaller for a small source, as many as
	 * fit.
	 */
	private Group defaultGroup() {

		Group group = new Group();
		group.width = Math.min(32 , source.width());
		group.height = Math.min(32 , source.height());
		group.count = Math.max(1 , (source.width() / group.width) * (source.height() / group.height));
		return group;

	}

	private void layout(NkContext context , MemoryStack stack) {

		//computed before the groups are laid out so each group can show its own problem under its name field
		destinationProblems = destinationProblems();
		updateBrushing();

		for(int i = 0 ; i < groups.size() ; i++) if(groupLayout(context , stack , i)) {

			//the group was removed, so the indices after it shifted
			break;

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		if(nk_button_text(context , "Add Group")) {

			copyPreviousGroups(1);

		}

		//groups can be removed, so the count is kept within what exists
		copyCount = Math.max(1 , Math.min(copyCount , groups.size()));

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		if(nk_button_text(context , "Copy " + copyCount + (copyCount == 1 ? " Previous Group" : " Previous Groups"))) copyPreviousGroups(copyCount);

		//a slider with one possible value has no range
		if(groups.size() > 1) {

			nk_layout_row_dynamic(context , 20 , 1);
			copyCountSlider[0] = copyCount;
			if(nk_slider_int(context , 1 , copyCountSlider , groups.size() , 1)) copyCount = copyCountSlider[0];

		}

		List<Selector> selectors = selectorsToBreak(BreakApartLayout.compute(source.width() , source.height() , groups));
		publishPreview(selectors);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_checkbox_text(context , "Skip Empty Selectors" , toByte(stack , skipEmpty))) skipEmpty = !skipEmpty;

		//only offered when it would do something; the setting is kept while hidden
		if(anyOverlapping) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_checkbox_text(context , "Don't Copy Overlapping Groups" , toByte(stack , dropOverlapping))) dropOverlapping = !dropOverlapping;

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_checkbox_text(context , "Remove Source Artboard" , toByte(stack , removeSource))) removeSource = !removeSource;

		int badDestination = -1;
		for(int i = 0 ; i < destinationProblems.length && badDestination == -1 ; i++) if(destinationProblems[i] != null) badDestination = i;

		int invalid = (int)selectors.stream().filter(x -> !x.valid()).count();
		int empty = skipEmpty ? editor.numberEmptyBreakApartSelectors(preview) : 0;
		int made = selectors.size() - invalid - empty;

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(invalid > 0) {

			String text = invalid + (invalid == 1 ? " selector runs" : " selectors run") + " off the source.";
			nk_text_colored(context , text , TEXT_LEFT|TEXT_CENTERED , NkColor.malloc(stack).set((byte)0xff , (byte)0x50 , (byte)0x50 , (byte)0xff));

		} else if(badDestination != -1) {

			String text = "Group " + (badDestination + 1) + ": " + destinationProblems[badDestination];
			nk_text_colored(context , text , TEXT_LEFT|TEXT_CENTERED , NkColor.malloc(stack).set((byte)0xff , (byte)0x50 , (byte)0x50 , (byte)0xff));

		} else {

			String text = made + (made == 1 ? " artboard" : " artboards") + (empty > 0 ? ", " + empty + " empty skipped." : ".");
			nk_text(context , text , TEXT_LEFT|TEXT_CENTERED);

		}

		boolean canFinish = invalid == 0 && made > 0 && badDestination == -1;

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
		//nothing happens on a press when the settings cannot be used; the status line above says why
		if(nk_button_text(context , canFinish ? "Break Apart" : "Can't Break Apart") && canFinish) {

			List<GroupOutput> outputs = new ArrayList<>();
			for(int i = 0 ; i < groups.size() ; i++) outputs.add(output(i));
			editor.eventPush(new BreakApartEvent(project , source , selectors , skipEmpty , removeSource , outputs));
			close();

		} else if(nk_button_text(context , "Cancel")) close();

	}

	/**
	 * Returns what the settings of the group at {@code index} ask the event to do with its new artboards.
	 */
	private GroupOutput output(int index) {

		DestinationFields fields = destinations.get(index);

		return switch(groups.get(index).destination) {

			case NONE -> GroupOutput.none();
			case ANIMATION -> GroupOutput.animation(fields.animationName.text());
			case ADD_TO_TILE_SET -> fields.newSet != null ? GroupOutput.addToNewSetOf(destinations.indexOf(fields.newSet)) : GroupOutput.addTo(fields.tileSet);
			case CREATE_TILE_SET -> GroupOutput.createTileSet(fields.tileSetName.text());

		};

	}

	/**
	 * Adds copies of the last {@code count} groups, in order, to the end of the list. The first copy starts after the previous group, or beside it
	 * if it is rectangular, with no offset if the group it copies started at an offset from the source; the rest keep their start modes and
	 * offsets so a repeated schema of groups lays out the same way.
	 */
	private void copyPreviousGroups(int count) {

		int from = groups.size() - count;
		for(int i = 0 ; i < count ; i++) {

			//from + i is always one of the original groups, never one of the copies being added
			Group source = groups.get(from + i);
			Group added = source.copy();
			if(i == 0) {

				//an offset from the top left of the source means nothing once the copy starts from the previous group
				if(source.start == StartMode.OFFSET || from + i == 0) added.x = added.y = 0;
				added.start = added.rectangular ? StartMode.BESIDE_PREVIOUS : StartMode.AFTER_PREVIOUS;

			}
			groups.add(added);
			DestinationFields copied = destinations.get(from + i);
			destinations.add(destinationsAfter(copied , copied.tileSet , copied.newSet));

		}

		//a copy that joins the new set of a group copied with it joins that group's copy, so a copied schema makes its own sets
		for(int i = 0 ; i < count ; i++) for(int k = 0 ; k < count ; k++) {

			if(destinations.get(from + i).newSet == destinations.get(from + k)) destinations.get(from + count + i).newSet = destinations.get(from + count + k);

		}

	}

	/**
	 * Lays out the settings of the group at {@code index}.
	 *
	 * @return {@code true} if the group was removed.
	 */
	private boolean groupLayout(NkContext context , MemoryStack stack , int index) {

		Group group = groups.get(index);

		//the group's name is in the color its selectors are drawn in, so the two can be matched up
		int color = BreakApartRender.groupColor(index);
		NkColor groupColor = NkColor.malloc(stack).set((byte)(color >>> 24) , (byte)(color >>> 16) , (byte)(color >>> 8) , (byte)color);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		nk_text_colored(context , "Group " + (index + 1) , TEXT_LEFT|TEXT_CENTERED , groupColor);
		if(groups.size() > 1 && nk_button_text(context , "Remove Group")) {

			groups.remove(index);
			DestinationFields removed = destinations.remove(index);
			//groups that joined its new tile set have to choose again
			for(DestinationFields x : destinations) if(x.newSet == removed) x.newSet = null;
			//deferred because Nuklear may still be using the field's buffers this frame
			Engine.THE_TEMPORAL.onTrue(() -> true , removed::free);
			return true;

		}

		if(index > 0) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_combo_begin_text(context , "Start: " + group.start.text , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , 160))) {

				for(StartMode mode : StartMode.values()) {

					nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
					if(nk_combo_item_text(context , mode.text , TEXT_LEFT|TEXT_CENTERED)) group.start = mode;

				}

				nk_combo_end(context);

			}

		}

		//names starting with # are hidden and give each property its own state, so every group can use the same names
		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		group.x = nk_propertyi(context , "#X Offset:" , -MAX_VALUE , group.x , MAX_VALUE , 1 , 1f);
		group.y = nk_propertyi(context , "#Y Offset:" , -MAX_VALUE , group.y , MAX_VALUE , 1 , 1f);

		//converts the offset so the group stays where it is
		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_checkbox_text(context , "Offset in Widths/Heights" , toByte(stack , group.offsetInSizes))) {

			group.offsetInSizes(!group.offsetInSizes , BreakApartLayout.effectiveVerticalGap(groups , index));

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		if(nk_checkbox_text(context , "Select By Brush" , toByte(stack , group.selectByBrush))) {

			//the brush edits one group at a time
			boolean ticked = !group.selectByBrush;
			for(Group x : groups) x.selectByBrush = false;
			group.selectByBrush = ticked;

		}

		//toggles on the left, sizes on the right
		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		if(nk_checkbox_text(context , "Rectangular" , toByte(stack , group.rectangular))) group.rectangular = !group.rectangular;
		group.width = nk_propertyi(context , "#Width:" , 1 , group.width , MAX_VALUE , 1 , 1f);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		if(nk_checkbox_text(context , "Auto V Gap" , toByte(stack , group.autoVerticalGap))) group.autoVerticalGap = !group.autoVerticalGap;
		group.height = nk_propertyi(context , "#Height:" , 1 , group.height , MAX_VALUE , 1 , 1f);

		//under the checkbox that shows it, in the column of the other sizes
		if(!group.autoVerticalGap) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
			nk_spacing(context , 1);
			group.verticalGap = nk_propertyi(context , "#V Gap:" , 0 , group.verticalGap , MAX_VALUE , 1 , 1f);

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		destinationRadio(context , stack , group , Destination.ANIMATION , "Make Animation");
		group.horizontalGap = nk_propertyi(context , "#H Gap:" , 0 , group.horizontalGap , MAX_VALUE , 1 , 1f);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		destinationRadio(context , stack , group , Destination.ADD_TO_TILE_SET , "Add to Tile Set");
		group.count = nk_propertyi(context , "#Count:" , 1 , group.count , MAX_VALUE , 1 , 1f);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		destinationRadio(context , stack , group , Destination.CREATE_TILE_SET , "Create Tile Set");
		if(group.rectangular) group.columns = nk_propertyi(context , "#Columns:" , 1 , group.columns , MAX_VALUE , 1 , 1f);

		DestinationFields fields = destinations.get(index);

		switch(group.destination) {

			case NONE -> {}
			case ANIMATION -> nameFieldLayout(context , fields.animationName);
			case ADD_TO_TILE_SET -> tileSetComboLayout(context , stack , index , fields);
			case CREATE_TILE_SET -> nameFieldLayout(context , fields.tileSetName);

		}

		//the problem may have been removed this frame by the Remove Group button of an earlier group
		String problem = index < destinationProblems.length ? destinationProblems[index] : null;
		if(problem != null) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			nk_text_colored(context , problem , TEXT_LEFT|TEXT_CENTERED , NkColor.malloc(stack).set((byte)0xff , (byte)0x50 , (byte)0x50 , (byte)0xff));

		}

		nk_layout_row_dynamic(context , 8 , 1);

		return false;

	}

	/**
	 * Lays out the radio button of one destination. Pressing the chosen one leaves the group's artboards loose again.
	 */
	private void destinationRadio(NkContext context , MemoryStack stack , Group group , Destination destination , String text) {

		boolean chosen = group.destination == destination;
		if(nk_radio_text(context , text , toByte(stack , chosen))) group.destination = chosen ? Destination.NONE : destination;

	}

	private void nameFieldLayout(NkContext context , NameField name) {

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		nk_edit_string(context , EDIT_FIELD , name.buffer , name.length , NAME_CAPACITY - 1 , SCNuklear.NO_FILTER);

	}

	/**
	 * Lays out the drop down of the tile sets the group at {@code index} can be added to: the project's sets, then the new sets of the other
	 * groups that create one.
	 */
	private void tileSetComboLayout(NkContext context , MemoryStack stack , int index , DestinationFields fields) {

		String label;
		if(fields.newSet != null) label = newTileSetName(destinations.indexOf(fields.newSet));
		else if(fields.tileSet != null) label = fields.tileSet.name();
		else label = "Choose a Tile Set";

		int height = Math.min(MAX_COMBO_HEIGHT , COMBO_ITEM_HEIGHT * Math.max(1 , numberFittingTileSets(index)));

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(!nk_combo_begin_text(context , label , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , height))) return;

		List<TileSet> sets = project.getTileSets();
		for(int i = 0 , number = sets.size() ; i < number ; i++) {

			TileSet set = sets.get(i);
			if(!tileSetFits(set , index)) continue;

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_combo_item_text(context , set.name() , TEXT_LEFT|TEXT_CENTERED)) {

				fields.tileSet = set;
				fields.newSet = null;

			}

		}

		for(int i = 0 ; i < groups.size() ; i++) {

			if(i == index || groups.get(i).destination != Destination.CREATE_TILE_SET || !newTileSetFits(destinations.get(i) , index)) continue;

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_combo_item_text(context , newTileSetName(i) , TEXT_LEFT|TEXT_CENTERED)) {

				fields.newSet = destinations.get(i);
				fields.tileSet = null;

			}

		}

		nk_combo_end(context);

	}

	/**
	 * Returns how the drop down names the new tile set of the group at {@code index}.
	 */
	private static String newTileSetName(int index) {

		return "Group " + (index + 1) + "'s Tile Set";

	}

	/**
	 * Returns whether the group at {@code index} puts its new artboards into {@code target}, which is either a {@link TileSet} of the project or
	 * the {@link DestinationFields} of a group creating a new tile set.
	 */
	private boolean addsTo(int index , Object target) {

		DestinationFields fields = destinations.get(index);

		return switch(groups.get(index).destination) {

			case ADD_TO_TILE_SET -> (fields.newSet != null ? fields.newSet : fields.tileSet) == target;
			case CREATE_TILE_SET -> fields == target;
			default -> false;

		};

	}

	/**
	 * Returns whether the new artboards of the group at {@code index} can join {@code target} by the size rule: with the tiles of
	 * {@code set}, if it exists, and of the earlier groups that add to {@code target}, every tile's width and height must be whole multiples
	 * of the smallest. Groups are added in order, so later groups are checked against earlier ones.
	 */
	private boolean fits(Object target , TileSet set , int index) {

		Group group = groups.get(index);
		int cellWidth = group.width , cellHeight = group.height;
		if(set != null && set.cellWidth() != 0) {

			cellWidth = Math.min(cellWidth , set.cellWidth());
			cellHeight = Math.min(cellHeight , set.cellHeight());

		}

		for(int i = 0 ; i < index ; i++) if(addsTo(i , target)) {

			cellWidth = Math.min(cellWidth , groups.get(i).width);
			cellHeight = Math.min(cellHeight , groups.get(i).height);

		}

		if(group.width % cellWidth != 0 || group.height % cellHeight != 0) return false;
		for(int i = 0 ; i < index ; i++) if(addsTo(i , target) && (groups.get(i).width % cellWidth != 0 || groups.get(i).height % cellHeight != 0)) return false;
		return set == null || set.fitsWith(cellWidth , cellHeight , cellWidth , cellHeight);

	}

	/**
	 * Returns whether the new artboards of the group at {@code index} can join {@code set}, a set of the project.
	 */
	private boolean tileSetFits(TileSet set , int index) {

		return fits(set , set , index);

	}

	/**
	 * Returns whether the new artboards of the group at {@code index} can join the new tile set of the group whose fields are {@code creator}.
	 */
	private boolean newTileSetFits(DestinationFields creator , int index) {

		return fits(creator , null , index);

	}

	private int numberFittingTileSets(int index) {

		int number = 0;
		List<TileSet> sets = project.getTileSets();
		for(int i = 0 , size = sets.size() ; i < size ; i++) if(tileSetFits(sets.get(i) , index)) number++;

		for(int i = 0 ; i < groups.size() ; i++) {

			if(i != index && groups.get(i).destination == Destination.CREATE_TILE_SET && newTileSetFits(destinations.get(i) , index)) number++;

		}

		return number;

	}

	/**
	 * Returns the selectors that become artboards: {@code all}, or, when overlapping groups aren't copied, those that don't overlap a kept
	 * selector of an earlier group. Overlaps are found again only when the selectors change.
	 */
	private List<Selector> selectorsToBreak(List<Selector> all) {

		if(!all.equals(laidOut)) {

			laidOut = all;
			overlapping = BreakApartLayout.overlapsEarlierGroup(all);
			anyOverlapping = false;
			for(boolean x : overlapping) anyOverlapping |= x;
			kept = null;

		}

		if(!dropOverlapping || !anyOverlapping) return laidOut;

		if(kept == null) {

			kept = new ArrayList<>();
			for(int i = 0 ; i < overlapping.length ; i++) if(!overlapping[i]) kept.add(laidOut.get(i));

		}

		return kept;

	}

	/**
	 * Gives the editor a new preview if the selectors or the skip empty setting changed. A new preview makes the render thread check
	 * every selector for emptiness again, so this is not done every frame.
	 */
	private void publishPreview(List<Selector> selectors) {

		if(preview != null && preview.skipEmpty() == skipEmpty && preview.selectors().equals(selectors)) return;

		preview = new Preview(source , selectors , skipEmpty);
		editor.breakApartPreview(preview);

	}

	/**
	 * Makes the destination fields of a group added after the group with the fields {@code previous}.
	 */
	private DestinationFields destinationsAfter(DestinationFields previous , TileSet tileSet , DestinationFields newSet) {

		DestinationFields made = new DestinationFields(
			nextName(previous.animationName.text() , ANIMATION_NAME) ,
			nextName(previous.tileSetName.text() , TILE_SET_NAME) ,
			tileSet
		);

		made.newSet = newSet;
		return made;

	}

	/**
	 * Returns the default name for a group added after one whose name is {@code previous}: {@code previous} with its ending number counted up, or
	 * followed by 2 if it does not end in a number. A blank name starts again from the source's name and {@code kind}.
	 */
	private String nextName(String previous , String kind) {

		if(previous.isBlank()) return source.name + kind + groups.size();

		int numberStart = previous.length();
		while(numberStart > 0 && Character.isDigit(previous.charAt(numberStart - 1))) numberStart--;

		//only a number set off by a space is counted up, and only if it is short enough to parse
		if(
			numberStart < previous.length() &&
			numberStart > 0 &&
			previous.charAt(numberStart - 1) == ' ' &&
			previous.length() - numberStart < 9
		) {

			return previous.substring(0 , numberStart) + (Integer.parseInt(previous.substring(numberStart)) + 1);

		}

		return previous + " 2";

	}

	/**
	 * Returns, for each group, why its destination cannot be used, or {@code null} if it can or the group has none.
	 */
	private String[] destinationProblems() {

		Set<String> takenAnimations = new HashSet<>();
		project.forEachAnimation(x -> takenAnimations.add(x.name()));

		String[] problems = new String[groups.size()];
		for(int i = 0 ; i < groups.size() ; i++) problems[i] = switch(groups.get(i).destination) {

			case NONE -> null;
			case ANIMATION -> animationNameProblem(i , takenAnimations);
			case ADD_TO_TILE_SET -> tileSetChoiceProblem(i);
			case CREATE_TILE_SET -> tileSetNameProblem(i);

		};

		return problems;

	}

	/**
	 * A name cannot be empty, the name of an animation already in the project, or the name of an earlier group's animation.
	 */
	private String animationNameProblem(int index , Set<String> taken) {

		String name = destinations.get(index).animationName.text();
		if(name.isEmpty()) return "The animation needs a name.";
		if(taken.contains(name)) return "An animation named " + name + " already exists.";

		for(int i = 0 ; i < index ; i++) if(groups.get(i).destination == Destination.ANIMATION && destinations.get(i).animationName.text().equals(name)) {

			return "Group " + (i + 1) + "'s animation has this name.";

		}

		return null;

	}

	/**
	 * A tile set must be chosen, still be in the project and accept the group's size.
	 */
	private String tileSetChoiceProblem(int index) {

		DestinationFields fields = destinations.get(index);

		if(fields.newSet != null) {

			//removing a group clears what joined its set, so the creator is always still in the list
			int creator = destinations.indexOf(fields.newSet);
			//kept chosen, so switching the other group's radio back and forth doesn't lose it
			if(groups.get(creator).destination != Destination.CREATE_TILE_SET) return "Group " + (creator + 1) + " no longer creates a tile set.";
			if(!newTileSetFits(fields.newSet , index)) return "This group's size doesn't fit " + newTileSetName(creator) + ".";
			return null;

		}

		//the set can be removed, for example by an undo, while the menu is open
		if(fields.tileSet != null && !project.getTileSets().contains(fields.tileSet)) fields.tileSet = null;

		if(fields.tileSet == null) return numberFittingTileSets(index) == 0 ? "No tile set fits this group's size." : "Choose a tile set.";
		if(!tileSetFits(fields.tileSet , index)) return "This group's size doesn't fit " + fields.tileSet.name() + ".";
		return null;

	}

	/**
	 * A name cannot be blank, the name of a tile set already in the project, or the name of an earlier group's new tile set.
	 */
	private String tileSetNameProblem(int index) {

		String name = destinations.get(index).tileSetName.text();
		if(name.isBlank()) return "The tile set needs a name.";
		if(!project.canNameTileSet(null , name)) return "A tile set named " + name + " already exists.";

		for(int i = 0 ; i < index ; i++) if(groups.get(i).destination == Destination.CREATE_TILE_SET && destinations.get(i).tileSetName.text().equals(name)) {

			return "Group " + (i + 1) + "'s tile set has this name.";

		}

		//an earlier group that joins this set adds its tiles first, so its size is the base this group has to fit
		DestinationFields own = destinations.get(index);
		if(!newTileSetFits(own , index)) {

			int first = 0;
			while(!addsTo(first , own)) first++;
			return "Group " + (first + 1) + " adds to this set first, and this group's size doesn't fit it.";

		}

		return null;

	}

	private void close() {

		if(finished) return;
		finished = true;

		lastGroups = new ArrayList<>();
		for(Group x : groups) lastGroups.add(x.copy());
		lastSkipEmpty = skipEmpty;
		lastRemoveSource = removeSource;
		lastDropOverlapping = dropOverlapping;

		hide();
		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , this::shutDown);

	}

	/**
	 * Takes the menu off the screen and out of the editor's preview.
	 */
	private void hide() {

		stopBrushing();
		editor.breakApartPreview(null);
		nuklear.removeUserInterface(ui);

		open = false;
		super.onFinish();

	}

	/**
	 * Starts the editor's break apart brush while a group selects by brush, and stops it when none does.
	 */
	private void updateBrushing() {

		boolean wanted = firstBrushGroup() != -1;
		if(wanted == brushing) return;

		if(wanted) editor.beginBreakApartBrush(this);
		else stopBrushing();
		brushing = wanted;

	}

	private void stopBrushing() {

		if(!brushing) return;

		brushing = false;
		hovering = false;
		lastPainted = null;
		editor.endBreakApartBrush();

	}

	/**
	 * Returns the index of the group the brush edits, which is the one group with Select By Brush ticked, or -1 if none is.
	 */
	private int firstBrushGroup() {

		for(int i = 0 ; i < groups.size() ; i++) if(groups.get(i).selectByBrush) return i;
		return -1;

	}

	/**
	 * Finds the pixel of the source under a world position, measured from its top left, into {@link #pixelX} and {@link #pixelTop}. Fields
	 * rather than a returned array, since the hover outline asks every frame.
	 *
	 * @return {@code true} if the position is on the source.
	 */
	private boolean sourcePixel(float worldX , float worldY) {

		pixelX = (int) Math.floor(worldX - source.leftX());
		pixelTop = (int) Math.floor(source.topY() - worldY);
		return pixelX >= 0 && pixelTop >= 0 && pixelX < source.width() && pixelTop < source.height();

	}

	private int pixelX , pixelTop;

	@Override public void press(float worldX , float worldY) {

		int index = firstBrushGroup();
		//a stroke started off the source is decided by the first cell it reaches
		lastPainted = null;
		if(index == -1 || !sourcePixel(worldX , worldY)) return;

		Group group = groups.get(index);
		Cell cell = new Cell(group.rowAt(pixelTop) , group.columnAt(pixelX));
		paintAdds = !occupied(index , cell);
		paint(index , group , cell);

	}

	@Override public void drag(float worldX , float worldY) {

		int index = firstBrushGroup();
		if(index == -1 || !sourcePixel(worldX , worldY)) return;

		Group group = groups.get(index);
		//compared before making a cell, since this runs every frame the button is held
		int row = group.rowAt(pixelTop) , column = group.columnAt(pixelX);
		if(lastPainted != null && lastPainted.row() == row && lastPainted.column() == column) return;

		Cell cell = new Cell(row , column);
		if(lastPainted == null) paintAdds = !occupied(index , cell);
		paint(index , group , cell);

	}

	/**
	 * Returns whether a selector of the group at {@code index} is in {@code cell}, as last laid out.
	 */
	private boolean occupied(int index , Cell cell) {

		return laidOut != null && BreakApartLayout.hasSelectorIn(laidOut , groups.get(index) , index , cell.row() , cell.column());

	}

	/**
	 * Adds a selector to the cell or takes it away, whichever the stroke does. A selector the settings make is taken away by remembering its
	 * cell as removed, and given back by forgetting that.
	 */
	private void paint(int index , Group group , Cell cell) {

		//only cells that change are recorded, so a stroke over empty cells doesn't remove selectors the settings make there later
		if(paintAdds) {

			if(!group.removed.remove(cell) && !occupied(index , cell)) group.added.add(cell);

		} else if(!group.added.remove(cell) && occupied(index , cell)) group.removed.add(cell);

		lastPainted = cell;

	}

	@Override public void hover(float worldX , float worldY , boolean overCanvas) {

		int index = firstBrushGroup();

		if(index == -1 || !overCanvas || !sourcePixel(worldX , worldY)) {

			if(hovering) editor.clearBreakApartHover();
			hovering = false;
			return;

		}

		Group group = groups.get(index);
		//the cell's corner, without making a cell every frame
		int x = group.gridX + group.columnAt(pixelX) * group.gridStepX , top = group.gridTop + group.rowAt(pixelTop) * group.gridStepY;
		int color = BreakApartRender.groupColor(index);

		//the editor is only given a new outline when it changed, so a still cursor allocates nothing
		if(hovering && x == hoverX && top == hoverTop && group.width == hoverWidth && group.height == hoverHeight && color == hoverColor) return;

		hovering = true;
		hoverX = x;
		hoverTop = top;
		hoverWidth = group.width;
		hoverHeight = group.height;
		hoverColor = color;

		float left = source.leftX() + x , bottom = source.topY() - top - group.height;
		editor.breakApartHover(left , bottom , left + group.width , bottom + group.height , color);

	}

	/**
	 * Closes the open break apart menu, if there is one, and frees what it owns. For the program closing while the menu is open.
	 */
	public static void shutDownOpen() {

		if(current != null) current.shutDown();

	}

	/**
	 * Frees the UI and the native buffers of the name fields. Closes the menu first if it is still open, which is the case when the
	 * program closes with the menu open.
	 */
	@Override public void shutDown() {

		if(freed) return;
		freed = true;
		if(current == this) current = null;

		if(!finished) {

			finished = true;
			hide();

		}

		ui.shutDown();
		destinations.forEach(DestinationFields::free);
		destinations.clear();
		laidOut = kept = null;
		overlapping = null;

	}

	@Override public boolean isFreed() {

		return freed;

	}

	/**
	 * What a group remembers for each destination, so switching between its radio buttons loses nothing.
	 */
	private static final class DestinationFields {

		final NameField animationName , tileSetName;
		//the existing set chosen, or the fields of the group whose new set is chosen; at most one is set
		TileSet tileSet;
		DestinationFields newSet;

		DestinationFields(String animationName , String tileSetName , TileSet tileSet) {

			this.animationName = new NameField(animationName);
			this.tileSetName = new NameField(tileSetName);
			this.tileSet = tileSet;

		}

		void free() {

			animationName.free();
			tileSetName.free();
			tileSet = null;
			newSet = null;

		}

	}

	/**
	 * Native buffers of a text field Nuklear edits.
	 */
	private static final class NameField {

		final ByteBuffer buffer = memCalloc(NAME_CAPACITY);
		final IntBuffer length = memCallocInt(1);

		NameField(String text) {

			ByteBuffer encoded = memUTF8(text , false);
			int length = Math.min(encoded.remaining() , NAME_CAPACITY - 1);
			for(int i = 0 ; i < length ; i++) buffer.put(i , encoded.get(i));
			this.length.put(0 , length);
			memFree(encoded);

		}

		String text() {

			return memUTF8(buffer , length.get(0));

		}

		void free() {

			memFree(buffer);
			memFree(length);

		}

	}

}
