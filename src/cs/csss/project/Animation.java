package cs.csss.project;

import java.util.Objects;
import java.util.function.Consumer;

import org.joml.Matrix4f;

import cs.bringover.cs.core.utils.data.FloatConsumer;
import cs.bringover.cs.core.utils.data.FloatSupplier;
import cs.csss.annotation.RenderThreadOnly;
import cs.csss.misc.utils.ThrowingConsumer;
import cs.csss.utils.FloatReference;
import sc.core.utils.SCTimer;

/**
 * Container for all information needed to create and edit animations.
 * 
 * <p>
 * 	Animations are collections of {@link cs.csss.project.AnimationFrame AnimationFrame}s, each an artboard and a time in milliseconds. Each
 * 	frame is the current frame for its time, then the timer restarts and the next frame becomes current. There is an animation-wide default
 * 	time, and frames can have their own.
 * </p>
 *
 * <p>
 * 	A frame of 0 milliseconds is turned off: it stays in the animation, but playback skips it, as NVQ consumers do. An animation whose frames
 * 	are all 0 milliseconds doesn't advance.
 * </p>
 * 
 * @author Chris Brown
 * 
 */
public class Animation extends ArtboardSet<AnimationFrame> {
	
	/**
	 * Default time in milliseconds of a new animation's frames.
	 */
	public static final float DEFAULT_FRAME_TIME = 100f;

	private FloatReference swapTime = new FloatReference(DEFAULT_FRAME_TIME);
	private SCTimer swapTimer = new SCTimer();

	private volatile int currentFrame;

	/**
	 * Returns the default time in milliseconds a frame takes. 
	 */
	public final FloatSupplier getFrameTime = swapTime::get;
	
	/**
	 * Sets the default time in milliseconds a frame takes. 
	 */
	public final FloatConsumer setFrameTime = swapTime::set;

	private boolean playing = false;

 	Animation(final String name) {

		super(name);

	}

	int appendArtboard(final Artboard artboard) {
		
		frames.add(newPosition(artboard));		
		//compute the x position the artboard should move to		
		return (frames.size() - 1) * frameWidth();
		
	}
	
	int xPositionForFrameAt(int index) {
			
		return index * frameWidth();
		
	}
	
	void replaceFrame(int index , Artboard artboard) {

		Objects.checkIndex(index , frames.size());
		//keep the replaced frame's position and timing
		AnimationFrame replaced = frames.get(index);
		frames.set(index , new AnimationFrame(artboard , replaced.time));

	}
	
	/**
	 * Puts an existing frame in this animation at the given index.
	 * 
	 * @param frame frame to put
	 * @param index index to put {@code frame}
	 * @throws NullPointerException if {@code frame} is <code>null</code>.
	 * @throws IndexOutOfBoundsException if {@code index} is out of bounds as an index for putting.
	 */
	public void putFrame(AnimationFrame frame , int index) {
		
		Objects.requireNonNull(frame);
		validateIndex(index);
		frames.add(index , frame);
		
	}
	
	/**
	 * Returns the current animation frame of this animation.
	 * 
	 * @return Current animation frame of this animation.
	 */
	public AnimationFrame getCurrentFrame() {
		
		return getFrame(currentFrame);
		
	}
	
	/**
	 * Gets an animaiton frame from the given index.
	 * 
	 * @param index � index of a frame
	 * @return Animation frame of this animation.
	 */
	public AnimationFrame getFrame(int index) {
		
		if(frames.size() == 0) return null;
		validateExistingIndex(index);
		return frames.get(index);
		
	}
		
	/**
	 * Returns the animation frame {@code artboard} belongs to.
	 * 
	 * @param artboard artboard whose owning frame is being searched for
	 * @return Animation frame whose artboard is {@code artboard}, or <code>null</code> if no frame in this animation contains {@code artboard}. 
	 */
	public AnimationFrame getFrameOf(Artboard artboard) {
		
		for(AnimationFrame f : frames) if(f.board == artboard) return f;
		return null;
	}
	
	AnimationFrame removeFrame(int index) {

		validateExistingIndex(index);
		AnimationFrame removed = frames.remove(index);
		//the frame after the removed one moves into its index and becomes active; if the last frame was removed, the one before it does
		currentFrame = Math.max(0 , Math.min(index , frames.size() - 1));
		return removed;
		
	}
	
	boolean removeFrame(Artboard artboard) {
		
		for(int i = 0 ; i < frames.size() ; i++) if(frames.get(i).board == artboard) {
				
			removeFrame(i);
			return true;
				
		}
		
		return false;
		
	}
	
	/**
	 * Sets the animation frame time at {@code index} to {@code newFrameTime}. 
	 * 
	 * @param index � index of an animation
	 * @param newFrameTime � new frame time for the animation at {@code newFrameTime}
	 */
	public void setFrameAsNonDefault(int index , final float newFrameTime) {

		validateExistingIndex(index);
		frames.get(index).time = new FloatReference(newFrameTime);
		
	}
	
	/**
	 * Gets the time of an animation.
	 * 
	 * @param index � animation frame index
	 * @return Time of the animation.
	 */
	public float getNonDefaultFrameTime(int index) {

		validateExistingIndex(index);
		return frames.get(index).time.get();
		
	}

	/**
	 * Returns whether this animation is playing.
	 * 
	 * @return Whether this animation is playing.
	 */
	public boolean playing() {
		
		return playing;
		
	}
	
	/**
	 * Toggles on or off whether this animation is playing.
	 */
	public void togglePlaying() {
		
		if(playing) pause();
		else start();
		
	}
	
	/**
	 * Starts playing this animation from its current frame.
	 */
	public void start() {

		swapTimer.start();
		//resumes from the selected frame rather than the first, so pausing and playing again continues where it left off
		if(currentFrame >= frames.size()) currentFrame = 0;
		//a turned off frame never shows, so playing starts from the next frame that does
		if(!frames.isEmpty() && frameDuration(currentFrame) <= 0) advanceFrame();
		playing = true;
		
	}
	
	/**
	 * Updates this animation.
	 */
	public void update() {
		
		if(!playing || frames.isEmpty()) return;
		//frames may have been removed while playing
		if(currentFrame >= frames.size()) currentFrame = 0;
		if(isCurrentFrameFinished()) advanceFrame();
						
	}
	
	/**
	 * Pauses this animation.
	 */
	public void pause() {
		
		swapTimer.reset();
		playing = false;
		
	}
	
	/**
	 * Gets the total time of the animation to complete, which is the sum of times of all frames. 
	 * 
	 * @return Total time of this animation.
	 */
	public float totalTime() {
		
		float time = 0f;
		for(int i = 0 ; i < frames.size() ; i++) time += frameDuration(i);
		return time;

	}

	/**
	 * Returns how many milliseconds the frame at {@code index} lasts. A frame of 0 milliseconds is turned off.
	 *
	 * @param index index of a frame
	 * @return Duration of the frame at {@code index} in milliseconds.
	 */
	public float frameDuration(int index) {

		return frames.get(index).time.get();

	}

	/**
	 * Returns the index of the frame that is showing {@code millis} milliseconds into the animation. Turned off frames never show, and times
	 * past the end give the last frame that does.
	 *
	 * @param millis a time since the start of the animation
	 * @return Index of the frame showing at {@code millis}, or 0 if this animation is empty or every frame is turned off.
	 */
	public int frameIndexAt(float millis) {

		float end = 0f;
		int lastShown = -1;
		for(int i = 0 ; i < frames.size() ; i++) {

			float duration = frameDuration(i);
			if(duration <= 0) continue;
			end += duration;
			lastShown = i;
			if(millis < end) return i;

		}

		return Math.max(0 , lastShown);

	}
	
	/**
	 * This method specifically returns the total amount of time of the current runthrough of the animation. 
	 * 
	 * @return Elapsed time since this animation's {@link Animation#start() start} method was invoked.
	 */
	public float elapsedTime() {
		
		float accum = 0f;
		for(int i = 0 ; i < currentFrame ; i++) accum += frameDuration(i);
		//pausing resets the timer's start to 0, which would make it read as the current system time
		return playing ? accum + (float) swapTimer.elapsedMillis() : accum;
		
	}
	
	/**
	 * Returns whether the current frame is completed.
	 * 
	 * @return {@code true} if the current frame is completed.
	 */
	private boolean isCurrentFrameFinished() {
		
		return swapTimer.elapsedMillis() >= frameDuration(currentFrame);

	}

	/**
	 * Moves to the next frame that isn't turned off, wrapping around to the start, and restarts the timer. If every frame is turned off, the
	 * current frame doesn't change.
	 */
	private void advanceFrame() {

		for(int step = 1 ; step <= frames.size() ; step++) {

			int next = (currentFrame + step) % frames.size();
			if(frameDuration(next) > 0) {

				currentFrame = next;
				break;

			}

		}

		swapTimer.start();

	}
	
	/**
	 * Sets the frame at {@code originalIndex} to the index {@code newIndex}.
	 * 
	 * @param originalIndex � index of some a frame
	 * @param newIndex � new index for the frame
	 */
	public void setFramePosition(int originalIndex , int newIndex) {
		
		AnimationFrame frame = frames.remove(originalIndex);
		frames.add(newIndex, frame);
		
	}
	
	/**
	 * Draws the current frame of this animation, an artboard, with the given projection and no view or model transform, so the projection
	 * maps world coordinates straight to whatever is being drawn to. The animation panel uses this to draw the frame into its preview
	 * texture.
	 * 
	 * @param projection projection matrix mapping world coordinates to the render target
	 */
	@RenderThreadOnly public void renderCurrentFrame(Matrix4f projection) {

		if(!frames.isEmpty()) renderFrame(currentFrame , projection);

	}

	/**
	 * Draws the frame at {@code index} the same way as {@link #renderCurrentFrame(Matrix4f) renderCurrentFrame}. The animation panel uses
	 * this to draw its frame thumbnails.
	 *
	 * @param index index of a frame
	 * @param projection projection matrix mapping world coordinates to the render target
	 */
	@RenderThreadOnly public void renderFrame(int index , Matrix4f projection) {

		AnimationFrame frame = getFrame(index);

		if(frame == null) return;

		frame.board.renderTo(projection);
		
	}

	/**
	 * Returns the width of a frame of this animation.
	 * 
	 * @return Width of frames of this animation
	 */
	public int frameWidth() {
		
		if(frames.size() == 0) return 0;
		return frames.get(0).board.width();
		
	}

	/**
	 * Returns the height of a frame of this animation.
	 * 
	 * @return Height of frames of this animation.
	 */
	public int frameHeight() {
		
		if(frames.size() == 0) return 0;
		return frames.get(0).board.height();
		
	}

	/**
	 * Used to get the left x coordinate of the first artboard in this animation. 
	 * 
	 * @return X coordinate of the left vertex of the first artboard of this animation.
	 */
	public float leftmostX() {
		
		return frames.get(0).board.leftX();
		
	}
	
	/**
	 * Sets the current animation frame to {@code index}.
	 * 
	 * @param frame � new current frame index
	 */
	public void currentFrameIndex(int frame) {

		currentFrame = frames.isEmpty() ? 0 : Math.clamp(frame , 0 , frames.size() - 1);
		//the new frame gets its full time
		if(playing) swapTimer.start();

	}

	/**
	 * Returns the current animation frame index.
	 * 
	 * @return Current animation frame index.
	 */
	public int currentFrameIndex() {
		
		return currentFrame;
		
	}
	
	/**
	 * Returns the number of animation frames of this animation.
	 * 
	 * @return Number of animation frames of this animation.
	 */
	public int numberFrames() {
		
		return frames.size();
		
	}
	
	/**
	 * Returns whether any animation frame has the given artboard.
	 * 
	 * @param artboard � some artboard
	 * @return {@code true} if some frame of the animation uses {@code artboard} 
	 */
	public boolean hasArtboard(Artboard artboard) {
		
		return frames.stream().anyMatch(frameTime -> frameTime.board == artboard);
		
	}

	/**
	 * Invokes {@code callback} for each animation frame.
	 * 
	 * @param callback � code to invoke for each animation frame
	 */
	public void forAllArtboards(Consumer<Artboard> callback) {
		
		frames.stream().map(AnimationFrame::board).forEach(callback);
		
	}

	/**
	 * Invokes {@code callback} for each frame of this animation, which can throw a {@code Throwable}. 
	 * 
	 * @param <ThrowType> � type of throwable error
	 * @param callback � code to invoke for each frame of this animation
	 * @throws ThrowType if the code in {@code callback} throws an exception.
	 */
	public <ThrowType extends Throwable> void forAllFrames(ThrowingConsumer<ThrowType , AnimationFrame> callback) throws ThrowType {
		
		for(int i = 0 ; i < frames.size() ; i++) callback.acceptOrThrow(frames.get(i));
		
	}
	
	boolean matchesDimensions(Artboard artboard) {
		
		return artboard.width() == frameWidth() && artboard.height() == frameHeight();
		
	}
	
	/**
	 * Sets the frame of the swap time.
	 * 
	 * @param time � a time for default frames
	 */
	public void setTime(float time) {
		
		swapTime.set(time);
		
	}
	
	/**
	 * Sets the frame at {@code frameIndex}'s time value to {@code time}. This controls the number of milliseconds that frame will last.
	 * 
	 * @param frameIndex index of a frame whose time is to be set
	 * @param time time to set for the frame at {@code frameIndex}
	 * @throws IndexOutOfBoundsException if {@code frameIndex} is not a valid frame index for this animation.
	 * @throws IllegalArgumentException if {@code time} is negative.
	 */
	public void setFrameTime(int frameIndex , float time) {
		
		if(time < 0) throw new IllegalArgumentException(time + " is invalid as a time value.");
		
		AnimationFrame frame = frames.get(frameIndex);
		if(time == defaultSwapTime().get()) frame.time = this.swapTime;
		//a frame still on the shared default gets its own container, otherwise setting it would change every default frame
		else if(frame.time == this.swapTime) frame.time = new FloatReference(time);
		else frame.time.set(time);
		
	}
	
	/**
	 * Sets the frame at {@code frameIndex}'s time value container to equal {@code timeContainer}. Changes to the refereced value in {@code timeContainer}
	 * will affect the frame at {@code frameIndex}.
	 * 
	 * @param frameIndex index of a frame whose time is to be set
	 * @param timeContainer container for a time value for the frame at {@code frameIndex}
	 * @throws IndexOutOfBoundsException if {@code frameIndex} is not a valid frame index for this animation.
	 * @throws NullPointerException if {@code timeContainer} is <code>null</code>.
	 */
	public void setFrameTime(int frameIndex , FloatReference timeContainer) {
		
		Objects.requireNonNull(timeContainer);
		
		frames.get(frameIndex).time = timeContainer;
		
	}

	/**
	 * Returns the width of all frames side by side, with no gap. Frames are not assumed to be the same size.
	 *
	 * @return Sum of the widths of the frames of this animation.
	 */
	int getTotalWidth() {

		int total = 0;
		for(AnimationFrame x : frames) total += x.board.width();
		return total;

	}

	/**
	 * Returns the height of the tallest frame of this animation.
	 *
	 * @return Greatest height of the frames of this animation, or 0 if it has none.
	 */
	int getMaxFrameHeight() {

		int max = 0;
		for(AnimationFrame x : frames) max = Math.max(max , x.board.height());
		return max;

	}
	
	/**
	 * Returns the index of an animation frame whose artboard is {@code artboard}, or {@literal -1} if the given artboard is not in this animation.
	 * 
	 * @param artboard � an artboard
	 * @return Index of an animation frame whose artboard is {@code artboard}, or {@literal -1} if it was not found.
	 */
	public int indexOf(Artboard artboard) {

		for(int i = 0 ; i < frames.size() ; i++) if(frames.get(i).board == artboard) return i;
		return -1;
		
	}
	
	@Override protected AnimationFrame newPosition(Artboard frame) {
		
		return new AnimationFrame(frame , swapTime);
		
	}
	
	/**
	 * Returns the default swap time.
	 * 
	 * @return The default swap time.
	 */
	public FloatReference defaultSwapTime() {
		
		return swapTime;
		
	}

	/**
	 * Returns the left U of this animation.
	 * 
	 * @param projectLeftMostX � leftmost x coordinate of the project
	 * @param projectRightMostX � rightmost x coordinate of the project
	 * @return Left U coordinate for this animation.
	 */
	public float leftU(float projectLeftMostX , float projectRightMostX) {
		
		if(numberFrames() == 0) return -1f;				
	 	AnimationFrame firstFrame = frames.get(0);
	 	float offset = firstFrame.board.leftX() - projectLeftMostX;
		return Math.abs(offset / (projectRightMostX - projectLeftMostX));
		
	}
	
	/**
	 * Returns the bottom V of this animation.
	 * 
	 * @param projectBottomY � bottommost y coordinate of the project
	 * @param projectTopY � topmost y coordinate of the project
	 * @return Bottom V coordinate for this animation. 
	 */
	public float bottomV(float projectBottomY , float projectTopY) {
		
		if(numberFrames() == 0) return -1f;		
		AnimationFrame firstFrame = frames.get(0);		
		float offset = firstFrame.board.bottomY() - projectBottomY;
		return Math.abs(offset / (projectTopY - projectBottomY));
		
	}
	
	/**
	 * Returns the top V coordinate of this animation.
	 * 
	 * @param projectBottomY � bottommost y coordinate of the project
	 * @param projectTopY � topmost y coordinate of the project
	 * @return Top V coordinate for this animation.
	 */
	public float topV(float projectBottomY , float projectTopY) {
		
		if(numberFrames() == 0) return -1f;		
		AnimationFrame firstFrame = frames.get(0);
		float offset = firstFrame.board.topY() - projectBottomY;
		return Math.abs(offset / (projectTopY - projectBottomY));
		
	}
	
	/**
	 * Returns the UV width of an animation frame.
	 * 
	 * @param projectLeftMostX � leftmost x coordinate of the project
	 * @param projectRightMostX � rightmost x coordinate of the project
	 * @return UV width of an animation frame.
	 */
	public float widthU(float projectLeftMostX , float projectRightMostX) {

		if(numberFrames() == 0) return -1f;	
		float projectWidth = projectRightMostX - projectLeftMostX;
		return Math.abs(frameWidth() / projectWidth);
		
	}

	/**
	 * Returns whether this animation is empty.
	 * 
	 * @return Whether this animation is empty.
	 */
	public boolean isEmpty() {
		
		return frames.isEmpty();
		
	}
	
}
