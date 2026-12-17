/**
 * 
 */
package cs.csss.ui.menus;

import static sc.core.ui.SCUIConstants.*;

import java.util.ArrayList;
import java.util.List;

import cs.csss.engine.Engine;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Used to flag an object as a UI dialogue. Some behavior of the program must be different if a dialogue is open, which this class helps track.
 * <p>
 * Dialogues made with {@link #Dialogue(SCNuklear , String)} also share one size and are tiled around the center of the window. They
 * are placed two to a row, with the right side of one and the left side of the other meeting at the center line; each new row goes above
 * the others, and the whole block is kept centered.
 * </p>
 */
public abstract class Dialogue {

	/**
	 * Width in pixels of every dialogue made with {@link #Dialogue(SCNuklear , String)}.
	 */
	public static final int WIDTH = 400;
	
	/**
	 * Height in pixels of every dialogue made with {@link #Dialogue(SCNuklear , String)}.
	 */
	public static final int HEIGHT = 350;
	
	/**
	 * Horizontal padding in pixels between two dialogues in a row.
	 */
	public static final int GAP_X = 8;
	
	/**
	 * Vertical padding in pixels between rows of dialogues.
	 */
	public static final int GAP_Y = 12;
	
	private static int openDialogues = 0;
	
	//in the order they opened; the main thread creates, lays out and closes dialogues
	private static final List<Dialogue> tiled = new ArrayList<>();
	
	/**
	 * The window of this dialogue, which is <code>null</code> if this dialogue was made without one.
	 */
	protected final SCUserInterface ui;
	
	private final SCNuklear nuklear;
	private boolean closed = false;
	private int lastX , lastY;
	
	/**
	 * Returns the number of open dialogues.
	 * 
	 * @return Number of open dialogues.
	 */
	public static int numberOpenDialogues() {
		
		return openDialogues;
		
	}
	
	/**
	 * Creates a dialogue that manages its own window.
	 */
	public Dialogue() {
		
		openDialogues++;
		ui = null;
		nuklear = null;
				
	}
	
	/**
	 * Creates a dialogue with a window of the shared size, which is placed with the other open dialogues.
	 * 
	 * @param nuklear the Nuklear factory
	 * @param title the title of the window
	 */
	public Dialogue(SCNuklear nuklear , String title) {
		
		openDialogues++;
		this.nuklear = nuklear;
		tiled.add(this);
		
		ui = new SCUserInterface(nuklear , title , 0 , 0 , WIDTH , HEIGHT);
		ui.flags |= UI_TITLED|UI_BORDERED;
		
		//the setters run every frame, so the tiling follows dialogues opening, closing and the window resizing
		ui.positioner.leftXSetter(this::tiledX).topYSetter(this::tiledY);
		
	}

	/**
	 * Invoke when the UI element is to close.
	 */
	public void onFinish() {
		
		openDialogues--;
		tiled.remove(this);
		
	}
	
	/**
	 * Removes the window of this dialogue and frees it, then finishes this dialogue. Does nothing after the first call, so it is safe to
	 * call from buttons. Subclasses free their own memory by overriding this and calling the super method.
	 */
	protected void closeDialogue() {
		
		if(closed) return;
		closed = true;
		
		nuklear.removeUserInterface(ui);
		//deferred because this may run during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);
		onFinish();
		
	}
	
	/**
	 * Returns whether this UI is closed.
	 * 
	 * @return Whether this UI is closed.
	 */
	public boolean closed() {
		
		return closed;
		
	}
	
	private int tiledX() {
		
		int index = tiled.indexOf(this);
		if(index == -1) return lastX;
		
		int count = tiled.size() , center = nuklear.windowWidth() / 2;
		boolean alone = index == count - 1 && count % 2 == 1;
		
		return lastX = alone ? center - WIDTH / 2 : index % 2 == 0 ? center - GAP_X / 2 - WIDTH : center + GAP_X / 2;
		
	}
	
	private int tiledY() {
		
		int index = tiled.indexOf(this);
		if(index == -1) return lastY;
		
		int rows = (tiled.size() + 1) / 2 , 
			//the newest row is the top one
			fromTop = rows - 1 - index / 2 , 
			top = (nuklear.windowHeight() - (rows * HEIGHT + (rows - 1) * GAP_Y)) / 2;
		
		//clamped so the title bar of a block taller than the window stays reachable
		return lastY = Math.max(0 , top + fromTop * (HEIGHT + GAP_Y));
		
	}
	
}
