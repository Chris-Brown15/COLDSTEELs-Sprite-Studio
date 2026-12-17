/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved. 
 */
package cs.csss.engine;

import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_MIDDLE;

import java.util.function.Predicate;

import cs.csss.ui.menus.Dialogue;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCNuklear;

/**
 * Menu for adding getting a name for a new tile set.
 */
public class TileSetMenu extends Dialogue {

	private SCTextEditor editor;
	private String givenName;
	public boolean ableToMake = false;
	private final Predicate<String> isUsable;
	
	/**
	 * Creates a menu for naming a new tile set.
	 * 
	 * @param nuklear the Nuklear factory
	 * @param isUsable whether a name can be used
	 */
	public TileSetMenu(SCNuklear nuklear , Predicate<String> isUsable) {
		
		super(nuklear , "New Tile Set");
		this.isUsable = isUsable;
		
		SCDynamicRow nameRow = ui.new SCDynamicRow(30);
		nameRow.new SCText("Name:" , TEXT_CENTERED|TEXT_MIDDLE);
		editor = nameRow.new SCTextEditor(255);
		
		ui.new SCDynamicRow(20).new SCText(() -> {

			String name = editor.toString();
			return name.isEmpty() || isUsable.test(name) ? "" : "That name can't be used.";

		});

		SCDynamicRow bottomRow = ui.new SCDynamicRow();
		bottomRow.new SCButton("Accept" , this::tryFinish);
		bottomRow.new SCButton("Cancel" , this::closeDialogue);
		

	}

	/**
	 * Checks whether the UI can be finished, and sets the name of the element after.
	 */
	protected void tryFinish() {
		
		ableToMake = isUsable.test(givenName = editor.toString());
		if (ableToMake) {
			
			super.closeDialogue();
			
		}
		
	}

	/**
	 * Returns the given name.
	 *
	 * @return The given name.
	 */
	public String getGivenName() {
	
		return givenName;
	}
	
	
	
}
