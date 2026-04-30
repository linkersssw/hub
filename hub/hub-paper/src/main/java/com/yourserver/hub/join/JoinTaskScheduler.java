package com.yourserver.hub.join;

interface JoinTaskScheduler {
    void runTask(Runnable task);

    void runTaskLater(Runnable task, long delayTicks);
}
