package com.yourserver.hub.action;

public interface Action {
    ActionType type();

    void execute(ActionContext context);
}
