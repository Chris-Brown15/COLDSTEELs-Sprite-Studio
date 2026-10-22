package cs.csss.engine;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import sc.core.graphics.SCOpenGLRenderer;

/**
 * Sprite Studio's access point to the renderer. All code should post to the renderer through this class rather than through
 * {@link SCOpenGLRenderer} directly.
 * <p>
 * 	When the renderer runs in its own thread, {@link SCOpenGLRenderer} always queues posted code. Code already running on the render
 * 	thread that posts more code and waits on the result would wait forever, because the queued code can only run after the current code
 * 	finishes. Much of Sprite Studio does exactly that, because it was written against the single threaded renderer, which runs posted
 * 	code immediately. This class restores that behavior: code posted from the render thread runs immediately, and code posted from any
 * 	other thread is queued as usual.
 * </p>
 *
 * @author Chris Brown
 *
 */
public final class CSSSRenderer {

	private final SCOpenGLRenderer renderer;

	private final Thread renderThread;

	/**
	 * Creates a renderer wrapping {@code renderer}.
	 *
	 * @param renderer the renderer of the display
	 * @throws NullPointerException if {@code renderer} is <code>null</code>.
	 */
	CSSSRenderer(SCOpenGLRenderer renderer) {

		this.renderer = Objects.requireNonNull(renderer);

		try {

			//in single threaded mode, this is the calling thread
			renderThread = renderer.make(Thread::currentThread).get();

		} catch (InterruptedException | ExecutionException e) {

			throw new IllegalStateException("Failed to find the render thread." , e);

		}

	}

	/**
	 * Returns whether the calling thread is the render thread.
	 *
	 * @return Whether the calling thread is the render thread.
	 */
	public boolean isRenderThread() {

		return Thread.currentThread() == renderThread;

	}

	/**
	 * Invokes {@code code} in the render thread. If called from the render thread, {@code code} is invoked immediately.
	 *
	 * @param code code to invoke
	 * @return Future for the completion of {@code code}.
	 */
	public Future<?> post(Runnable code) {

		if(!isRenderThread()) return renderer.post(code);

		if(code != null) code.run();
		return CompletableFuture.completedFuture(null);

	}

	/**
	 * Invokes {@code code} in the render thread, keyed by {@code key}. If called from the render thread, {@code code} is invoked
	 * immediately.
	 *
	 * @param key key identifying {@code code}, used by {@link #isInQueue(int)}
	 * @param code code to invoke
	 * @return Future for the completion of {@code code}.
	 */
	public Future<?> post(int key , Runnable code) {

		if(!isRenderThread()) return renderer.post(key , code);

		if(code != null) code.run();
		return CompletableFuture.completedFuture(null);

	}

	/**
	 * Creates an object in the render thread. If called from the render thread, the object is created immediately.
	 *
	 * @param <T> type of object to create
	 * @param constructor code creating the object
	 * @return Future containing the created object once it is complete.
	 */
	public <T> Future<T> make(Supplier<T> constructor) {

		if(!isRenderThread()) return renderer.make(constructor);

		return CompletableFuture.completedFuture(Objects.requireNonNull(constructor).get());

	}

	/**
	 * Returns whether code posted with {@code key} is queued and not yet invoked.
	 *
	 * @param key key of posted code
	 * @return Whether code posted with {@code key} is waiting to be invoked.
	 */
	public boolean isInQueue(int key) {

		return renderer.isInQueue(key);

	}

	/**
	 * Returns the underlying STEEL Core renderer.
	 *
	 * @return The underlying renderer.
	 */
	public SCOpenGLRenderer underlying() {

		return renderer;

	}

}
