package cs.csss.project;

import cs.csss.utils.FloatReference;

/**
 * Class for singlular animation frames: an artboard and how many milliseconds it shows for. A frame whose time container is its
 * animation's {@link Animation#defaultSwapTime() default} follows changes to the default. A frame of 0 milliseconds is turned off.
 */
public class AnimationFrame extends ArtboardSetPosition {

	FloatReference time;

	AnimationFrame(Artboard board , FloatReference time) {

		super(board);
		this.time = time;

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
	 * Sets the time of this animation frame.
	 * 
	 * @param time a new frame time
	 */
	public void time(FloatReference time) {
		
		this.time = time;
		
	}
	
	/**
	 * Returns the container for the amount of time this animation frame lasts.
	 * 
	 * @return Container for the amount of time this frame lasts.
	 */
	public FloatReference timeContainer() {
		
		return time;
		
	}
	
}
