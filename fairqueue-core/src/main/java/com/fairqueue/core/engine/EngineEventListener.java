package com.fairqueue.core.engine;

import com.fairqueue.core.model.QueueSnapshot;

/**
 * Listener notified when {@link QueueEngine} completes a state mutation or configuration update.
 */
@FunctionalInterface
public interface EngineEventListener {

    void onEngineUpdated(QueueSnapshot latestSnapshot);
}
