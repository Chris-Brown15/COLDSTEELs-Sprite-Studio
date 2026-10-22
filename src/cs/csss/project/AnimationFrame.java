package cs.csss.project;

import java.util.function.Supplier;

import cs.csss.utils.FloatReference;
import sc.core.utils.SCIntReferencer;

/**
 * Class for singlular animation frames.
 */
public class AnimationFrame {
	
	final Artboard board;
	FloatReference time;
	sc.core.utils.SCIntReferencer frames;
	
	/**
	 * This is used in a similar way to the reference primitives above. If the owning animation changes its default swap type, we want
	 * animation frames that are 'default' to reflect that change.
	 */
	private Supplier<AnimationSwapType> swapTypeGetter;
	
	AnimationFrame(Artboard frame , SCIntReferencer frames , FloatReference time , Supplier<AnimationSwapType> swapType) {
		
		this.board = frame;
		this.time = time;
		this.swapTypeGetter = swapType;
		this.frames = frames;
		
	}
	
	/**
	 * Returns the name of the artboard belonging to this frame.
	 * 
	 * @return The name of the artboard belonging to this frame.
	 */
	public String artboardName() {
		
		return board.name;
		
	}
	
	/**
	 * Returns the time of this frame.
	 * 
	 * @return The time of this frame.
	 */
	public float time() {
		
		return time.get();
		
	}
	
	/**
	 * Returns the number of updates of this frame.
	 * 
	 * @return The number of updates of this frame.
	 */
	public int updates() {
		
		return frames.get();
		
	}
	
	/**
	 * Sets the time of this animation frame.
	 * 
	 * @param time � a new frame time
	 */
	public void time(FloatReference time) {
		
		this.time = time;
		
	}
	
	/**
	 * Sets the amount of updates this animation frame.
	 * 
	 * @param updates � a new amount of updates
	 */
	public void updates(SCIntReferencer updates) {
		
		this.frames = updates;
		
	}
	
	/**
	 * Returns the swap type of this animation frame.
	 * 
	 * @return Swap type of this animation frame.
	 */
	public AnimationSwapType swapType() {
		
		return swapTypeGetter.get();
		
	}

	/**
	 * Returns the artboard corresponding to this frame.
	 * 
	 * @return Artboard corresponding to this frame.
	 */
	public Artboard board() {
		
		return board;
		
	}
	
	/**
	 * Returns the container for the number of updates this animation frame has set. 
	 * 
	 * @return Container for updates for this frame.
	 */
	public SCIntReferencer updatesContainer() {
		
		return frames;
		
	}
	
	/**
	 * Returns the container for the amount of time this animation frame lasts.
	 * 
	 * @return Container for the amount of time this frame lasts.
	 */
	public FloatReference timeContainer() {
		
		return time;
		
	}
	
	Supplier<AnimationSwapType> swapTypeGetter() {

		return swapTypeGetter;

	}

	void swapType(Supplier<AnimationSwapType> swapTypeGetter) {
		
		this.swapTypeGetter = swapTypeGetter;
		
	}
	
}
