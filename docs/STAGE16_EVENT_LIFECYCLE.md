# Stage16 — Event & Lifecycle Unification

## Scope

Stage16 centralizes observation of module and setting changes and introduces a safe client-thread task ingress queue. It does not add a network listener or WebSocket server.

## Change observation

`ModuleManager.startChangeTracking()` is called after profile initialization. The manager snapshots each registered module's enabled state and each setting's serialized value. At the end of the module tick pass it compares the live state with the snapshot and emits `ControlEvent` notifications for differences.

This captures changes made through the ClickGUI, keybind handling, profile loading, and `ModuleControl`, rather than only changes made through the API. Events are delivered synchronously on the client thread during the tick. Listener exceptions are isolated and logged.

Newly registered modules are added to the observed baseline when tracking is active. The event payload remains immutable/defensively copied through `ControlEvent`.

## Client thread queue

`ClientCore.getClientTaskQueue()` exposes `ClientTaskQueue`:

- `execute(Runnable)` enqueues fire-and-forget work.
- `submit(Callable<T>)` returns a `CompletableFuture<T>`.
- `drain()` executes at most 128 tasks and is called at the beginning of the client tick.
- Task failures are logged; a failed task does not stop later tasks.

A future transport adapter must enqueue all Minecraft state mutations through this queue. It must not call Minecraft APIs from its network thread. A submitted future completes when the client thread executes the task.

## Lifecycle

The existing `Module.setEnabled` callback and cleanup semantics are retained for compatibility. `ModuleManager` remains the registry and lifecycle coordinator. Event publication is now based on observed state transitions, avoiding duplicate notifications when the same state is changed through different entry points.

## Verification

Run `./gradlew.bat clean build`, then `./gradlew.bat runClient`.

Suggested checks:
1. Toggle a module through ClickGUI and verify one `MODULE_ENABLED_CHANGED` event for the transition.
2. Toggle the same module using its keybind and verify the same event.
3. Change a setting through ClickGUI and verify one `SETTING_VALUE_CHANGED` event.
4. Change a setting through `ModuleControl` and verify one event.
5. Enqueue work from a background thread using `ClientTaskQueue.submit`; verify it runs on the client tick and its future completes.
6. Enqueue more than 128 tasks and verify the queue continues draining over subsequent ticks.

## Limitations

- No WebSocket, HTTP endpoint, authentication, or desktop application is included.
- Change events are observed at tick cadence, not synchronously at the exact GUI input callback.
- The queue is an execution boundary, not a security boundary. A future external transport still needs authentication, validation, rate limiting, and lifecycle shutdown handling.
- The existing module lifecycle callbacks remain in place; a full dependency-injection rewrite is deferred to avoid destabilizing the current modules.
